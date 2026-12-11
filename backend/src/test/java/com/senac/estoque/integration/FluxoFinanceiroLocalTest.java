
package com.senac.estoque.integration;

import tools.jackson.databind.JsonNode;
import com.senac.estoque.repository.MovimentacaoRepository;
import com.senac.estoque.repository.ProdutoRepository;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import java.math.BigDecimal;
import java.io.ByteArrayOutputStream;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@ActiveProfiles("local")
class FluxoFinanceiroLocalTest {

    private static final String SENHA_ADMIN =
            ControleAcessoLocalTest.SENHA_ADMIN;

    private static final String BANCO_TESTE =
            "jdbc:h2:mem:teste-financeiro;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE";

    @DynamicPropertySource
    static void credenciaisAdmin(DynamicPropertyRegistry registry) {
        registry.add("ADMIN_EMAIL", () -> "admin@example.com");
        registry.add("ADMIN_PASSWORD", () -> SENHA_ADMIN);

        registry.add("spring.datasource.url", () -> BANCO_TESTE);
        registry.add("spring.datasource.username", () -> "sa");
        registry.add("spring.datasource.password", () -> "");
        registry.add("spring.datasource.driver-class-name", () -> "org.h2.Driver");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "create-drop");
    }

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private Environment environment;

    @Autowired
    private MovimentacaoRepository movimentacaoRepository;

    @Autowired
    private ProdutoRepository produtoRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void limparDadosH2() {
        jdbcTemplate.update("DELETE FROM auth_rate_limit_state");
        com.senac.estoque.security.TenantContext.set(1L);
        assertEquals(BANCO_TESTE,
                environment.getProperty("spring.datasource.url"),
                "Os testes devem utilizar exclusivamente o banco temporário.");

        movimentacaoRepository.deleteAll();
        produtoRepository.deleteAll();
    }

    @AfterEach
    void limparTenantDeTeste() {
        com.senac.estoque.security.TenantContext.clear();
    }

    @Test
    void cadastraProdutoRegistraVendaECalculaResumoComJwt() {

        assertEquals(BANCO_TESTE,
                environment.getProperty("spring.datasource.url"));

        ResponseEntity<JsonNode> login = AuthCookieTestSupport.login(
                restTemplate, "admin@example.com", SENHA_ADMIN);

        assertEquals(200, login.getStatusCode().value(), String.valueOf(login.getBody()));

        assertFalse(login.getBody().has("token"), "JWT must not be exposed in JSON");
        String token = AuthCookieTestSupport.authCookieValue(login.getHeaders());
        assertNotNull(token);

        HttpHeaders authHeaders = AuthCookieTestSupport.authenticatedHeaders(restTemplate, token);

        Map<String, Object> produtoRequest = Map.of(
                "nome", "Produto de teste financeiro",
                "descricao", "Fluxo automatizado em banco local isolado",
                "precoUnitario", new BigDecimal("12.50"),
                "custoCompraUnitario", new BigDecimal("8.00"),
                "precoVendaUnitario", new BigDecimal("12.50"),
                "quantidadeEstoque", 10,
                "estoqueMinimo", 0
        );

        ResponseEntity<JsonNode> produtoResponse = restTemplate.exchange(
                "/api/produtos",
                HttpMethod.POST,
                new HttpEntity<>(produtoRequest, authHeaders),
                JsonNode.class
        );

        assertEquals(200, produtoResponse.getStatusCode().value());

        long produtoId = produtoResponse.getBody().path("id").asLong();

        assertMoneyEquals("8.00",
                produtoResponse.getBody().path("custoCompraUnitario"));

        assertMoneyEquals("12.50",
                produtoResponse.getBody().path("precoVendaUnitario"));

        Map<String, Object> vendaRequest = Map.of(
                "produtoId", produtoId,
                "tipo", "SAIDA",
                "motivo", "VENDA",
                "quantidade", 3,
                "observacao", "Teste local de venda"
        );

        ResponseEntity<JsonNode> vendaResponse = restTemplate.exchange(
                "/api/movimentacoes",
                HttpMethod.POST,
                new HttpEntity<>(vendaRequest, authHeaders),
                JsonNode.class
        );

        assertEquals(200, vendaResponse.getStatusCode().value());

        assertMoneyEquals("8.00",
                vendaResponse.getBody().path("custoCompraUnitarioSnapshot"));

        assertMoneyEquals("12.50",
                vendaResponse.getBody().path("precoVendaUnitarioSnapshot"));

        ResponseEntity<JsonNode> resumo = restTemplate.exchange(
                "/api/relatorios/financeiro?inicio=2000-01-01&fim=2100-12-31",
                HttpMethod.GET,
                new HttpEntity<>(authHeaders),
                JsonNode.class
        );

        assertEquals(200, resumo.getStatusCode().value());

        assertEquals(3L,
                resumo.getBody().path("quantidadeVendida").asLong());

        assertMoneyEquals("37.50", resumo.getBody().path("faturamento"));
        assertMoneyEquals("24.00", resumo.getBody().path("custoMercadoriasVendidas"));
        assertMoneyEquals("13.50", resumo.getBody().path("lucroBruto"));
        assertMoneyEquals("0.00", resumo.getBody().path("prejuizo"));
        assertMoneyEquals("13.50", resumo.getBody().path("resultadoFinanceiro"));
    }

    @Test
    void descontaPerdaDeEstoqueDoResultadoSemAfetarCMVDasVendas() {

        String token = autenticarAdmin();
        HttpHeaders authHeaders = headersComToken(token);

        long mouseId = criarProduto(
                authHeaders, "Mouse", "40.00", "60.00", 10);

        long biscoitoId = criarProduto(
                authHeaders, "Biscoito", "10.00", "25.00", 37);

        registrarSaida(authHeaders, mouseId, "VENDA", 10);
        registrarSaida(authHeaders, biscoitoId, "PERDA", 37);

        ResponseEntity<JsonNode> resumo = restTemplate.exchange(
                "/api/relatorios/financeiro?inicio=2000-01-01&fim=2100-12-31",
                HttpMethod.GET,
                new HttpEntity<>(authHeaders),
                JsonNode.class
        );

        assertEquals(200, resumo.getStatusCode().value());

        assertEquals(10L,
                resumo.getBody().path("quantidadeVendida").asLong());

        assertEquals(37L,
                resumo.getBody().path("quantidadePerdida").asLong());

        assertMoneyEquals("600.00", resumo.getBody().path("faturamento"));
        assertMoneyEquals("400.00", resumo.getBody().path("custoMercadoriasVendidas"));
        assertMoneyEquals("200.00", resumo.getBody().path("lucroBruto"));
        assertMoneyEquals("0.00", resumo.getBody().path("prejuizo"));
        assertMoneyEquals("370.00", resumo.getBody().path("perdasMercadorias"));
        assertMoneyEquals("-170.00", resumo.getBody().path("resultadoFinanceiro"));

        JsonNode produtoPerdido =
                resumo.getBody().path("produtosPerdidos").get(0);

        assertEquals(1,
                resumo.getBody().path("produtosPerdidos").size());

        assertEquals("Biscoito",
                produtoPerdido.path("nomeProduto").asText());

        assertEquals(37L,
                produtoPerdido.path("quantidadePerdida").asLong());

        assertMoneyEquals("10.00",
                produtoPerdido.path("custoUnitarioHistorico"));

        assertMoneyEquals("370.00",
                produtoPerdido.path("valorTotalPerdido"));
    }

    @Test
    void salvaPdfDeRelatorioComJwtNoH2() {

        String token = autenticarAdmin();

        HttpHeaders headers = AuthCookieTestSupport.authenticatedHeaders(restTemplate, token);
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);

        ByteArrayOutputStream pdfBytes = new ByteArrayOutputStream();
        try (PDDocument pdf = new PDDocument()) {
            pdf.addPage(new PDPage());
            pdf.save(pdfBytes);
        } catch (java.io.IOException exception) {
            throw new AssertionError("Could not create a valid PDF fixture.", exception);
        }

        ByteArrayResource arquivo = new ByteArrayResource(pdfBytes.toByteArray()) {

            @Override
            public String getFilename() {
                return "relatorio-local.pdf";
            }
        };

        MultiValueMap<String, Object> form =
                new LinkedMultiValueMap<>();

        HttpHeaders filePartHeaders = new HttpHeaders();
        filePartHeaders.setContentType(MediaType.APPLICATION_PDF);
        form.add("arquivo", new HttpEntity<>(arquivo, filePartHeaders));
        form.add("nome", "relatorio-local.pdf");

        ResponseEntity<JsonNode> resposta = restTemplate.exchange(
                "/api/relatorios",
                HttpMethod.POST,
                new HttpEntity<>(form, headers),
                JsonNode.class
        );

        assertEquals(200, resposta.getStatusCode().value());

        assertEquals("relatorio-local.pdf",
                resposta.getBody().path("nome").asText());
    }

    private String autenticarAdmin() {
        ResponseEntity<JsonNode> login = AuthCookieTestSupport.login(
                restTemplate, "admin@example.com", SENHA_ADMIN);

        assertEquals(200, login.getStatusCode().value());

        assertFalse(login.getBody().has("token"), "JWT must not be exposed in JSON");
        String token = AuthCookieTestSupport.authCookieValue(login.getHeaders());
        assertNotNull(token);

        return token;
    }

    private HttpHeaders headersComToken(String token) {
        return AuthCookieTestSupport.authenticatedHeaders(restTemplate, token);
    }

    private long criarProduto(
            HttpHeaders headers,
            String nome,
            String custo,
            String venda,
            int estoque) {

        Map<String, Object> produtoRequest = Map.of(
                "nome", nome,
                "descricao", "Cenário automatizado de perdas",
                "precoUnitario", new BigDecimal(venda),
                "custoCompraUnitario", new BigDecimal(custo),
                "precoVendaUnitario", new BigDecimal(venda),
                "quantidadeEstoque", estoque,
                "estoqueMinimo", 0
        );

        ResponseEntity<JsonNode> response = restTemplate.exchange(
                "/api/produtos",
                HttpMethod.POST,
                new HttpEntity<>(produtoRequest, headers),
                JsonNode.class
        );

        assertEquals(200, response.getStatusCode().value());

        return response.getBody().path("id").asLong();
    }

    private void registrarSaida(
            HttpHeaders headers,
            long produtoId,
            String motivo,
            int quantidade) {

        Map<String, Object> saida = Map.of(
                "produtoId", produtoId,
                "tipo", "SAIDA",
                "motivo", motivo,
                "quantidade", quantidade,
                "observacao", "Teste local de " + motivo.toLowerCase()
        );

        ResponseEntity<JsonNode> response = restTemplate.exchange(
                "/api/movimentacoes",
                HttpMethod.POST,
                new HttpEntity<>(saida, headers),
                JsonNode.class
        );

        assertEquals(200, response.getStatusCode().value());
    }

    private void assertMoneyEquals(String expected, JsonNode actual) {

        assertEquals(
                0,
                new BigDecimal(expected).compareTo(actual.decimalValue()),
                "Valor esperado: " + expected
                        + "; valor recebido: " + actual
        );
    }
}
