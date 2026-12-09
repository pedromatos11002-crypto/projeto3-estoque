
package com.senac.estoque.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.senac.estoque.repository.MovimentacaoRepository;
import com.senac.estoque.repository.NotificacaoRepository;
import com.senac.estoque.repository.ProdutoRepository;
import com.senac.estoque.repository.RegistroAuditoriaRepository;
import com.senac.estoque.repository.SolicitacaoProdutoRepository;
import com.senac.estoque.repository.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.core.env.Environment;
import org.springframework.http.*;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("local")
class ControleAcessoLocalTest {

    private static final String BANCO_TESTE =
            "jdbc:h2:mem:teste-acesso;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE";

    private static final String EMAIL_FUNCIONARIO =
            "funcionario.acesso@example.com";

    private static final String EMAIL_SEGUNDO_FUNCIONARIO =
            "segundo.funcionario@example.com";

    private static final String SENHA_FUNCIONARIO =
            UUID.randomUUID() + "A1!";

    static final String SENHA_ADMIN =
            UUID.randomUUID() + "A1!";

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

    @Autowired private TestRestTemplate restTemplate;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private ProdutoRepository produtoRepository;
    @Autowired private MovimentacaoRepository movimentacaoRepository;
    @Autowired private SolicitacaoProdutoRepository solicitacaoRepository;
    @Autowired private NotificacaoRepository notificacaoRepository;
    @Autowired private RegistroAuditoriaRepository auditoriaRepository;
    @Autowired private Environment environment;

    @BeforeEach
    void prepararBancoLocal() {

        com.senac.estoque.security.TenantContext.set(1L);

        assertTrue(environment.acceptsProfiles(
                org.springframework.core.env.Profiles.of("local")));

        assertEquals(
                BANCO_TESTE,
                environment.getProperty("spring.datasource.url"),
                "Os testes devem utilizar exclusivamente o banco temporario."
        );

        solicitacaoRepository.deleteAll();
        notificacaoRepository.deleteAll();
        auditoriaRepository.deleteAll();
        movimentacaoRepository.deleteAll();
        produtoRepository.deleteAll();

        usuarioRepository.findByEmailIgnoreCase(EMAIL_FUNCIONARIO)
                .ifPresent(usuarioRepository::delete);

        usuarioRepository.findByEmailIgnoreCase(EMAIL_SEGUNDO_FUNCIONARIO)
                .ifPresent(usuarioRepository::delete);
    }

    @AfterEach
    void limparTenantDeTeste() {
        com.senac.estoque.security.TenantContext.clear();
    }

    @Test
    void funcionarioNaoRecebeFinanceiroESoConsegueSolicitarAlteracoes() {

        String adminToken = autenticar(
                "admin@example.com", SENHA_ADMIN, HttpStatus.OK);

        JsonNode funcionario = criarFuncionario(adminToken);

        assertFalse(funcionario.has("senha"));

        String funcionarioToken = autenticar(
                EMAIL_FUNCIONARIO, SENHA_FUNCIONARIO, HttpStatus.OK);

        HttpHeaders adminHeaders = headers(adminToken);
        HttpHeaders funcionarioHeaders = headers(funcionarioToken);

        long produtoAdmin = criarProduto(
                adminHeaders, "Produto protegido", "8.00", "12.00");

        ResponseEntity<JsonNode> consulta = restTemplate.exchange(
                "/api/produtos",
                HttpMethod.GET,
                new HttpEntity<>(funcionarioHeaders),
                JsonNode.class
        );

        assertEquals(HttpStatus.OK, consulta.getStatusCode());

        JsonNode produtoVisivel =
                encontrarProduto(consulta.getBody(), produtoAdmin);

        assertTrue(produtoVisivel.has("custoCompraUnitario"));
        assertTrue(produtoVisivel.get("custoCompraUnitario").isNull());
        assertTrue(produtoVisivel.get("lucroBrutoUnitario").isNull());

        assertEquals(403, status(
                "/api/relatorios/financeiro?inicio=2026-01-01&fim=2026-01-31",
                HttpMethod.GET, funcionarioHeaders, null));

        assertEquals(403, status(
                "/api/produtos/valor-total",
                HttpMethod.GET, funcionarioHeaders, null));

        assertEquals(403, status(
                "/api/categorias",
                HttpMethod.POST, funcionarioHeaders,
                Map.of("nome", "Proibida")));

        assertEquals(403, status(
                "/api/produtos/" + produtoAdmin,
                HttpMethod.DELETE, funcionarioHeaders, null));

        ResponseEntity<JsonNode> criado = restTemplate.exchange(
                "/api/produtos",
                HttpMethod.POST,
                new HttpEntity<>(Map.of(
                        "nome", "Produto do operador",
                        "quantidadeEstoque", 3,
                        "estoqueMinimo", 1
                ), funcionarioHeaders),
                JsonNode.class
        );

        assertEquals(HttpStatus.OK, criado.getStatusCode());

        assertTrue(criado.getBody().get("custoCompraUnitario").isNull());
        assertTrue(criado.getBody().get("precoVendaUnitario").isNull());

        long funcionarioId = usuarioRepository
                .findByEmailIgnoreCase(EMAIL_FUNCIONARIO)
                .orElseThrow().getId();

        ResponseEntity<JsonNode> movimentacao = restTemplate.exchange(
                "/api/movimentacoes",
                HttpMethod.POST,
                new HttpEntity<>(Map.of(
                        "produtoId", criado.getBody().get("id").asLong(),
                        "tipo", "SAIDA",
                        "motivo", "AJUSTE",
                        "quantidade", 1
                ), funcionarioHeaders),
                JsonNode.class
        );

        assertEquals(HttpStatus.OK, movimentacao.getStatusCode());

        assertEquals(funcionarioId,
                movimentacao.getBody().get("usuarioId").asLong());

        assertTrue(movimentacao.getBody()
                .get("custoCompraUnitarioSnapshot").isNull());

        ResponseEntity<JsonNode> pedido = restTemplate.exchange(
                "/api/solicitacoes-produto",
                HttpMethod.POST,
                new HttpEntity<>(Map.of(
                        "produtoId", criado.getBody().get("id").asLong(),
                        "tipo", "ALTERACAO",
                        "justificativa", "Corrigir descrição do item",
                        "nome", "Produto revisado",
                        "descricao", "Descrição aprovada",
                        "estoqueMinimo", 2
                ), funcionarioHeaders),
                JsonNode.class
        );

        assertEquals(HttpStatus.OK, pedido.getStatusCode());

        long requestId = pedido.getBody().get("id").asLong();

        assertEquals(403, status(
                "/api/solicitacoes-produto/" + requestId + "/decisao",
                HttpMethod.PATCH,
                funcionarioHeaders,
                Map.of("status", "APROVADA")));

        assertEquals(200, status(
                "/api/solicitacoes-produto/" + requestId + "/decisao",
                HttpMethod.PATCH,
                adminHeaders,
                Map.of("status", "APROVADA")));

        ResponseEntity<JsonNode> aprovado = restTemplate.exchange(
                "/api/produtos/" + criado.getBody().get("id").asLong(),
                HttpMethod.GET,
                new HttpEntity<>(adminHeaders),
                JsonNode.class
        );

        assertEquals("Produto revisado",
                aprovado.getBody().get("nome").asText());

        ResponseEntity<JsonNode> atividades = restTemplate.exchange(
                "/api/atividades",
                HttpMethod.GET,
                new HttpEntity<>(funcionarioHeaders),
                JsonNode.class
        );

        assertEquals(HttpStatus.OK, atividades.getStatusCode());
        assertTrue(atividades.getBody().size() > 0);

        atividades.getBody().forEach(atividade ->
                assertEquals(funcionarioId,
                        atividade.get("usuarioId").asLong()));

        ResponseEntity<JsonNode> notificacoes = restTemplate.exchange(
                "/api/notificacoes",
                HttpMethod.GET,
                new HttpEntity<>(funcionarioHeaders),
                JsonNode.class
        );

        assertTrue(notificacoes.getBody().toString()
                .contains("SOLICITACAO_APROVADA"));
    }

    @Test
    void funcionarioNaoRecebeSnapshotsFinanceirosNaApiMasAdministradorRecebe() {
        String adminToken = autenticar("admin@example.com", SENHA_ADMIN, HttpStatus.OK);
        JsonNode funcionario = criarFuncionario(adminToken);
        String funcionarioToken = autenticar(EMAIL_FUNCIONARIO, SENHA_FUNCIONARIO, HttpStatus.OK);
        HttpHeaders adminHeaders = headers(adminToken);
        HttpHeaders funcionarioHeaders = headers(funcionarioToken);
        long produtoId = criarProduto(adminHeaders, "Produto financeiro", "8.00", "12.00");

        ResponseEntity<JsonNode> employeeResponse = restTemplate.exchange(
                "/api/movimentacoes", HttpMethod.POST,
                new HttpEntity<>(Map.of("produtoId", produtoId, "tipo", "ENTRADA",
                        "motivo", "AJUSTE", "quantidade", 1), funcionarioHeaders),
                JsonNode.class);
        assertEquals(HttpStatus.OK, employeeResponse.getStatusCode());
        assertTrue(employeeResponse.getBody().get("custoCompraUnitarioSnapshot").isNull());
        assertTrue(employeeResponse.getBody().get("precoVendaUnitarioSnapshot").isNull());

        ResponseEntity<JsonNode> employeeList = restTemplate.exchange(
                "/api/movimentacoes", HttpMethod.GET,
                new HttpEntity<>(funcionarioHeaders), JsonNode.class);
        assertEquals(HttpStatus.OK, employeeList.getStatusCode());
        JsonNode employeeEntry = null;
        for (JsonNode entry : employeeList.getBody()) {
            if (entry.get("id").asLong() == employeeResponse.getBody().get("id").asLong()) employeeEntry = entry;
        }
        assertNotNull(employeeEntry);
        assertTrue(employeeEntry.get("custoCompraUnitarioSnapshot").isNull());
        assertTrue(employeeEntry.get("precoVendaUnitarioSnapshot").isNull());

        ResponseEntity<JsonNode> adminList = restTemplate.exchange(
                "/api/movimentacoes", HttpMethod.GET,
                new HttpEntity<>(adminHeaders), JsonNode.class);
        JsonNode adminEntry = null;
        for (JsonNode entry : adminList.getBody()) {
            if (entry.get("id").asLong() == employeeResponse.getBody().get("id").asLong()) adminEntry = entry;
        }
        assertNotNull(adminEntry);
        assertEquals(0, new BigDecimal("8.00").compareTo(
                new BigDecimal(adminEntry.get("custoCompraUnitarioSnapshot").asText())));
        assertEquals(0, new BigDecimal("12.00").compareTo(
                new BigDecimal(adminEntry.get("precoVendaUnitarioSnapshot").asText())));
    }

    @Test
    void autorizacaoDeEdicaoEIndividualEDeUsoUnico() {

        String adminToken = autenticar(
                "admin@example.com", SENHA_ADMIN, HttpStatus.OK);

        HttpHeaders adminHeaders = headers(adminToken);

        criarFuncionario(adminToken);

        criarFuncionarioComEmail(
                adminToken, EMAIL_SEGUNDO_FUNCIONARIO);

        HttpHeaders funcionarioHeaders = headers(autenticar(
                EMAIL_FUNCIONARIO,
                SENHA_FUNCIONARIO,
                HttpStatus.OK));

        HttpHeaders segundoFuncionarioHeaders = headers(autenticar(
                EMAIL_SEGUNDO_FUNCIONARIO,
                SENHA_FUNCIONARIO,
                HttpStatus.OK));

        long produtoId = criarProduto(
                adminHeaders, "Produto original", "8.00", "12.00");

        long outroProdutoId = criarProduto(
                adminHeaders, "Outro produto", "10.00", "20.00");

        String rotaProduto = "/api/produtos/" + produtoId;

        Map<String, Object> alteracao = Map.of(
                "nome", "Produto atualizado",
                "descricao", "Alteracao autorizada",
                "estoqueMinimo", 5
        );

        // Sem autorizacao, a edicao deve ser bloqueada.
        assertFalse(possuiAutorizacao(
                produtoId, funcionarioHeaders));

        assertEquals(403, status(
                rotaProduto,
                HttpMethod.PUT,
                funcionarioHeaders,
                alteracao));

        // Solicitar autorizacao.
        ResponseEntity<JsonNode> pedido = restTemplate.exchange(
                "/api/solicitacoes-produto",
                HttpMethod.POST,
                new HttpEntity<>(Map.of(
                        "produtoId", produtoId,
                        "tipo", "AUTORIZACAO_EDICAO",
                        "justificativa", "Atualizar informacoes do produto"
                ), funcionarioHeaders),
                JsonNode.class
        );

        assertEquals(HttpStatus.OK, pedido.getStatusCode());

        long solicitacaoId = pedido.getBody().path("id").asLong();

        // Solicitacao pendente nao permite editar.
        assertFalse(possuiAutorizacao(
                produtoId, funcionarioHeaders));

        assertEquals(403, status(
                rotaProduto,
                HttpMethod.PUT,
                funcionarioHeaders,
                alteracao));

        // Funcionario nao pode aprovar a propria solicitacao.
        assertEquals(403, status(
                "/api/solicitacoes-produto/" + solicitacaoId + "/decisao",
                HttpMethod.PATCH,
                funcionarioHeaders,
                Map.of("status", "APROVADA")));

        // Administrador aprova.
        assertEquals(200, status(
                "/api/solicitacoes-produto/" + solicitacaoId + "/decisao",
                HttpMethod.PATCH,
                adminHeaders,
                Map.of("status", "APROVADA")));

        assertTrue(possuiAutorizacao(
                produtoId, funcionarioHeaders));

        // Aprovar nao deve alterar automaticamente o produto.
        assertEquals("Produto original",
                consultarProduto(produtoId, adminHeaders)
                        .path("nome").asText());

        // Outro funcionario nao pode usar a autorizacao.
        assertFalse(possuiAutorizacao(
                produtoId, segundoFuncionarioHeaders));

        assertEquals(403, status(
                rotaProduto,
                HttpMethod.PUT,
                segundoFuncionarioHeaders,
                alteracao));

        // Autorizacao nao vale para outros produtos.
        assertFalse(possuiAutorizacao(
                outroProdutoId, funcionarioHeaders));

        assertEquals(403, status(
                "/api/produtos/" + outroProdutoId,
                HttpMethod.PUT,
                funcionarioHeaders,
                alteracao));

        // Funcionario autorizado realiza a edicao.
        ResponseEntity<JsonNode> editado = restTemplate.exchange(
                rotaProduto,
                HttpMethod.PUT,
                new HttpEntity<>(alteracao, funcionarioHeaders),
                JsonNode.class
        );

        assertEquals(HttpStatus.OK, editado.getStatusCode());

        assertEquals("Produto atualizado",
                editado.getBody().path("nome").asText());

        assertTrue(editado.getBody()
                .path("custoCompraUnitario").isNull());

        assertTrue(editado.getBody()
                .path("precoVendaUnitario").isNull());

        // Confirma que a alteracao foi salva.
        JsonNode produtoAtualizado =
                consultarProduto(produtoId, adminHeaders);

        assertEquals("Produto atualizado",
                produtoAtualizado.path("nome").asText());

        assertEquals(5,
                produtoAtualizado.path("estoqueMinimo").asInt());

        assertEquals(10,
                produtoAtualizado.path("quantidadeEstoque").asInt());

        assertMoneyEquals("8.00",
                produtoAtualizado.path("custoCompraUnitario"));

        assertMoneyEquals("12.00",
                produtoAtualizado.path("precoVendaUnitario"));

        // Autorizacao deve ser consumida.
        assertFalse(possuiAutorizacao(
                produtoId, funcionarioHeaders));

        assertEquals("UTILIZADA",
                solicitacaoRepository.findById(solicitacaoId)
                        .orElseThrow().getStatus());

        // Segunda tentativa deve ser bloqueada.
        assertEquals(403, status(
                rotaProduto,
                HttpMethod.PUT,
                funcionarioHeaders,
                Map.of(
                        "nome", "Segunda alteracao",
                        "estoqueMinimo", 9
                )));

        assertEquals("Produto atualizado",
                consultarProduto(produtoId, adminHeaders)
                        .path("nome").asText());
    }

    @Test
    void autorizacaoNaoPermiteAlterarPrecosOuQuantidade() {

        String adminToken = autenticar(
                "admin@example.com", SENHA_ADMIN, HttpStatus.OK);

        HttpHeaders adminHeaders = headers(adminToken);

        criarFuncionario(adminToken);

        HttpHeaders funcionarioHeaders = headers(autenticar(
                EMAIL_FUNCIONARIO,
                SENHA_FUNCIONARIO,
                HttpStatus.OK));

        long produtoId = criarProduto(
                adminHeaders, "Produto financeiro", "8.00", "12.00");

        ResponseEntity<JsonNode> pedido = restTemplate.exchange(
                "/api/solicitacoes-produto",
                HttpMethod.POST,
                new HttpEntity<>(Map.of(
                        "produtoId", produtoId,
                        "tipo", "AUTORIZACAO_EDICAO",
                        "justificativa", "Atualizar nome do produto"
                ), funcionarioHeaders),
                JsonNode.class
        );

        assertEquals(HttpStatus.OK, pedido.getStatusCode());

        long solicitacaoId = pedido.getBody().path("id").asLong();

        assertEquals(200, status(
                "/api/solicitacoes-produto/" + solicitacaoId + "/decisao",
                HttpMethod.PATCH,
                adminHeaders,
                Map.of("status", "APROVADA")));

        Map<String, Object> alteracao = Map.of(
                "nome", "Produto revisado",
                "estoqueMinimo", 2,
                "quantidadeEstoque", 999,
                "custoCompraUnitario", new BigDecimal("0.01"),
                "precoVendaUnitario", new BigDecimal("9999.00"),
                "precoUnitario", new BigDecimal("9999.00")
        );

        int resultado = status(
                "/api/produtos/" + produtoId,
                HttpMethod.PUT,
                funcionarioHeaders,
                alteracao);

        // O backend pode rejeitar os campos proibidos
        // ou ignora-los e salvar apenas os campos permitidos.
        assertTrue(
                resultado == 200 ||
                resultado == 400 ||
                resultado == 403,
                "Resposta inesperada: " + resultado
        );

        JsonNode produto = consultarProduto(
                produtoId, adminHeaders);

        assertEquals(10,
                produto.path("quantidadeEstoque").asInt());

        assertMoneyEquals("8.00",
                produto.path("custoCompraUnitario"));

        assertMoneyEquals("12.00",
                produto.path("precoVendaUnitario"));

        if (resultado == 200) {
            assertEquals("Produto revisado",
                    produto.path("nome").asText());

            assertFalse(possuiAutorizacao(
                    produtoId, funcionarioHeaders));
        }
    }

    @Test
    void contaDesativadaBloqueiaLoginETokenJaEmitido() {

        String adminToken = autenticar(
                "admin@example.com", SENHA_ADMIN, HttpStatus.OK);

        criarFuncionario(adminToken);

        String funcionarioToken = autenticar(
                EMAIL_FUNCIONARIO,
                SENHA_FUNCIONARIO,
                HttpStatus.OK);

        assertEquals(200, status(
                "/api/usuarios/" + usuarioRepository
                        .findByEmailIgnoreCase(EMAIL_FUNCIONARIO)
                        .orElseThrow().getId() + "/status",
                HttpMethod.PATCH,
                headers(adminToken),
                Map.of("ativo", false)));

        assertEquals(401, status(
                "/api/produtos",
                HttpMethod.GET,
                headers(funcionarioToken),
                null));

        ResponseEntity<JsonNode> disabledLogin = respostaLogin(EMAIL_FUNCIONARIO, SENHA_FUNCIONARIO);
        ResponseEntity<JsonNode> wrongPasswordLogin = respostaLogin(EMAIL_FUNCIONARIO, "senha-incorreta");
        ResponseEntity<JsonNode> unknownLogin = respostaLogin("nao-cadastrado@example.com", SENHA_FUNCIONARIO);
        assertEquals(HttpStatus.UNAUTHORIZED, disabledLogin.getStatusCode());
        assertEquals(HttpStatus.UNAUTHORIZED, wrongPasswordLogin.getStatusCode());
        assertEquals(HttpStatus.UNAUTHORIZED, unknownLogin.getStatusCode());
        assertEquals(disabledLogin.getBody().path("message").asText(),
                unknownLogin.getBody().path("message").asText());
        assertEquals(disabledLogin.getBody().path("message").asText(),
                wrongPasswordLogin.getBody().path("message").asText());
    }

    @Test
    void limitaTentativasDeLoginPorContaERetornaMensagemDeBloqueio() {
        String email = "tentativa-" + UUID.randomUUID() + "@example.test";
        for (int i = 0; i < 4; i++) {
            ResponseEntity<JsonNode> failed = respostaLogin(email, "senha-incorreta");
            assertEquals(HttpStatus.UNAUTHORIZED, failed.getStatusCode());
            assertEquals("E-mail ou senha inv\u00e1lidos.", failed.getBody().path("message").asText());
        }

        ResponseEntity<JsonNode> locked = respostaLogin(email, "senha-incorreta");
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, locked.getStatusCode());
        assertTrue(locked.getBody().path("message").asText().contains("Muitas tentativas"));
        assertEquals(HttpStatus.TOO_MANY_REQUESTS,
                respostaLogin(email, "senha-incorreta").getStatusCode());
    }

    @Test
    void configuracoesSistemaSaoPersistidasERestritasAoAdministrador() {

        String adminToken = autenticar(
                "admin@example.com", SENHA_ADMIN, HttpStatus.OK);

        criarFuncionario(adminToken);

        HttpHeaders adminHeaders = headers(adminToken);

        HttpHeaders funcionarioHeaders = headers(autenticar(
                EMAIL_FUNCIONARIO,
                SENHA_FUNCIONARIO,
                HttpStatus.OK));

        Map<String, Object> configuracao = Map.of(
                "nomeComercio", "Comércio de teste",
                "documento", "12.345.678/0001-90",
                "emailContato", "contato@example.com",
                "telefone", "(11) 5555-0100",
                "estoqueBaixoPadrao", 8,
                "diasAlertaValidade", 14
        );

        assertEquals(403, status(
                "/api/configuracoes/sistema",
                HttpMethod.GET,
                funcionarioHeaders,
                null));

        assertEquals(403, status(
                "/api/configuracoes/sistema",
                HttpMethod.PUT,
                funcionarioHeaders,
                configuracao));

        assertEquals(200, status(
                "/api/configuracoes/sistema",
                HttpMethod.PUT,
                adminHeaders,
                configuracao));

        ResponseEntity<JsonNode> response = restTemplate.exchange(
                "/api/configuracoes/sistema",
                HttpMethod.GET,
                new HttpEntity<>(adminHeaders),
                JsonNode.class
        );

        assertEquals(HttpStatus.OK, response.getStatusCode());

        assertEquals("Comércio de teste",
                response.getBody().get("nomeComercio").asText());

        assertEquals(8,
                response.getBody().get("estoqueBaixoPadrao").asInt());

        assertEquals(14,
                response.getBody().get("diasAlertaValidade").asInt());
    }

    private boolean possuiAutorizacao(
            long produtoId, HttpHeaders headers) {

        ResponseEntity<JsonNode> response = restTemplate.exchange(
                "/api/produtos/" + produtoId + "/autorizacao-edicao",
                HttpMethod.GET,
                new HttpEntity<>(headers),
                JsonNode.class
        );

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertTrue(response.getBody().path("autorizado").isBoolean());

        return response.getBody().path("autorizado").asBoolean();
    }

    private JsonNode consultarProduto(
            long produtoId, HttpHeaders headers) {

        ResponseEntity<JsonNode> response = restTemplate.exchange(
                "/api/produtos/" + produtoId,
                HttpMethod.GET,
                new HttpEntity<>(headers),
                JsonNode.class
        );

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());

        return response.getBody();
    }

    private JsonNode criarFuncionario(String adminToken) {
        return criarFuncionarioComEmail(
                adminToken, EMAIL_FUNCIONARIO);
    }

    private JsonNode criarFuncionarioComEmail(
            String adminToken, String email) {

        ResponseEntity<JsonNode> response = restTemplate.exchange(
                "/api/usuarios",
                HttpMethod.POST,
                new HttpEntity<>(Map.of(
                        "nome", "Operador de teste",
                        "email", email,
                        "senha", SENHA_FUNCIONARIO
                ), headers(adminToken)),
                JsonNode.class
        );

        assertEquals(HttpStatus.CREATED, response.getStatusCode());

        return response.getBody();
    }

    private long criarProduto(
            HttpHeaders headers,
            String nome,
            String custo,
            String venda) {

        ResponseEntity<JsonNode> response = restTemplate.exchange(
                "/api/produtos",
                HttpMethod.POST,
                new HttpEntity<>(Map.of(
                        "nome", nome,
                        "custoCompraUnitario", custo,
                        "precoVendaUnitario", venda,
                        "quantidadeEstoque", 10,
                        "estoqueMinimo", 1
                ), headers),
                JsonNode.class
        );

        assertEquals(HttpStatus.OK, response.getStatusCode());

        return response.getBody().get("id").asLong();
    }

    private String autenticar(
            String email,
            String senha,
            HttpStatus expected) {

        ResponseEntity<JsonNode> response = respostaLogin(email, senha);
        assertEquals(expected, response.getStatusCode(), String.valueOf(response.getBody()));

        return response.getBody() != null
                ? response.getBody().path("token").asText()
                : "";
    }

    private ResponseEntity<JsonNode> respostaLogin(String email, String senha) {

        HttpHeaders requestHeaders = new HttpHeaders();
        requestHeaders.setContentType(MediaType.APPLICATION_JSON);

        ResponseEntity<JsonNode> response = restTemplate.exchange(
                "/api/auth/login",
                HttpMethod.POST,
                new HttpEntity<>(Map.of(
                        "email", email,
                        "senha", senha
                ), requestHeaders),
                JsonNode.class
        );

        return response;
    }

    private HttpHeaders headers(String token) {

        HttpHeaders headers = new HttpHeaders();

        headers.setBearerAuth(token);
        headers.setContentType(MediaType.APPLICATION_JSON);

        return headers;
    }

    private int status(
            String path,
            HttpMethod method,
            HttpHeaders headers,
            Object body) {

        return restTemplate.exchange(
                path,
                method,
                new HttpEntity<>(body, headers),
                JsonNode.class
        ).getStatusCode().value();
    }

    private JsonNode encontrarProduto(JsonNode produtos, long id) {

        for (JsonNode produto : produtos) {
            if (produto.path("id").asLong() == id) {
                return produto;
            }
        }

        fail("Produto não retornado pela API.");

        return null;
    }

    private void assertMoneyEquals(String esperado, JsonNode atual) {

        assertTrue(atual.isNumber(),
                "O campo financeiro deve conter um numero.");

        assertEquals(
                0,
                new BigDecimal(esperado).compareTo(atual.decimalValue())
        );
    }
}
