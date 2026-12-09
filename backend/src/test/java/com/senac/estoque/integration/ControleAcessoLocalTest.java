package com.senac.estoque.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.senac.estoque.repository.MovimentacaoRepository;
import com.senac.estoque.repository.NotificacaoRepository;
import com.senac.estoque.repository.ProdutoRepository;
import com.senac.estoque.repository.RegistroAuditoriaRepository;
import com.senac.estoque.repository.SolicitacaoProdutoRepository;
import com.senac.estoque.repository.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.core.env.Environment;
import org.springframework.http.*;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("local")
class ControleAcessoLocalTest {

    private static final String EMAIL_FUNCIONARIO = "funcionario.acesso@example.com";
    private static final String SENHA_FUNCIONARIO = UUID.randomUUID() + "A1!";
    static final String SENHA_ADMIN = UUID.randomUUID() + "A1!";

    @DynamicPropertySource
    static void credenciaisAdmin(DynamicPropertyRegistry registry) {
        registry.add("ADMIN_EMAIL", () -> "admin@example.com");
        registry.add("ADMIN_PASSWORD", () -> SENHA_ADMIN);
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
        assertTrue(environment.acceptsProfiles(org.springframework.core.env.Profiles.of("local")));
        solicitacaoRepository.deleteAll();
        notificacaoRepository.deleteAll();
        auditoriaRepository.deleteAll();
        movimentacaoRepository.deleteAll();
        produtoRepository.deleteAll();
        usuarioRepository.findByEmailIgnoreCase(EMAIL_FUNCIONARIO).ifPresent(usuarioRepository::delete);
    }

    @Test
    void funcionarioNaoRecebeFinanceiroESoConsegueSolicitarAlteracoes() {
        String adminToken = autenticar("admin@example.com", SENHA_ADMIN, HttpStatus.OK);
        JsonNode funcionario = criarFuncionario(adminToken);
        assertFalse(funcionario.has("senha"));

        String funcionarioToken = autenticar(EMAIL_FUNCIONARIO, SENHA_FUNCIONARIO, HttpStatus.OK);
        HttpHeaders adminHeaders = headers(adminToken);
        HttpHeaders funcionarioHeaders = headers(funcionarioToken);
        long produtoAdmin = criarProduto(adminHeaders, "Produto protegido", "8.00", "12.00");

        ResponseEntity<JsonNode> consulta = restTemplate.exchange(
                "/api/produtos", HttpMethod.GET, new HttpEntity<>(funcionarioHeaders), JsonNode.class);
        assertEquals(HttpStatus.OK, consulta.getStatusCode());
        JsonNode produtoVisivel = encontrarProduto(consulta.getBody(), produtoAdmin);
        assertTrue(produtoVisivel.has("custoCompraUnitario"));
        assertTrue(produtoVisivel.get("custoCompraUnitario").isNull());
        assertTrue(produtoVisivel.get("lucroBrutoUnitario").isNull());
        assertEquals(403, status("/api/relatorios/financeiro?inicio=2026-01-01&fim=2026-01-31",
                HttpMethod.GET, funcionarioHeaders, null));
        assertEquals(403, status("/api/produtos/valor-total", HttpMethod.GET, funcionarioHeaders, null));
        assertEquals(403, status("/api/categorias", HttpMethod.POST, funcionarioHeaders, Map.of("nome", "Proibida")));
        assertEquals(403, status("/api/produtos/" + produtoAdmin, HttpMethod.DELETE, funcionarioHeaders, null));

        ResponseEntity<JsonNode> criado = restTemplate.exchange("/api/produtos", HttpMethod.POST,
                new HttpEntity<>(Map.of("nome", "Produto do operador", "quantidadeEstoque", 3,
                        "estoqueMinimo", 1), funcionarioHeaders), JsonNode.class);
        assertEquals(HttpStatus.OK, criado.getStatusCode());
        assertTrue(criado.getBody().get("custoCompraUnitario").isNull());
        assertTrue(criado.getBody().get("precoVendaUnitario").isNull());
        long funcionarioId = usuarioRepository.findByEmailIgnoreCase(EMAIL_FUNCIONARIO).orElseThrow().getId();
        ResponseEntity<JsonNode> movimentacao = restTemplate.exchange("/api/movimentacoes", HttpMethod.POST,
                new HttpEntity<>(Map.of("produtoId", criado.getBody().get("id").asLong(),
                        "tipo", "SAIDA", "motivo", "AJUSTE", "quantidade", 1), funcionarioHeaders), JsonNode.class);
        assertEquals(HttpStatus.OK, movimentacao.getStatusCode());
        assertEquals(funcionarioId, movimentacao.getBody().get("usuarioId").asLong());
        assertTrue(movimentacao.getBody().get("custoCompraUnitarioSnapshot").isNull());

        ResponseEntity<JsonNode> pedido = restTemplate.exchange("/api/solicitacoes-produto", HttpMethod.POST,
                new HttpEntity<>(Map.of("produtoId", criado.getBody().get("id").asLong(),
                        "tipo", "ALTERACAO", "justificativa", "Corrigir descriÃ§Ã£o do item",
                        "nome", "Produto revisado", "descricao", "DescriÃ§Ã£o aprovada",
                        "estoqueMinimo", 2), funcionarioHeaders), JsonNode.class);
        assertEquals(HttpStatus.OK, pedido.getStatusCode());
        long requestId = pedido.getBody().get("id").asLong();

        assertEquals(403, status("/api/solicitacoes-produto/" + requestId + "/decisao",
                HttpMethod.PATCH, funcionarioHeaders, Map.of("status", "APROVADA")));
        assertEquals(200, status("/api/solicitacoes-produto/" + requestId + "/decisao",
                HttpMethod.PATCH, adminHeaders, Map.of("status", "APROVADA")));
        ResponseEntity<JsonNode> aprovado = restTemplate.exchange(
                "/api/produtos/" + criado.getBody().get("id").asLong(),
                HttpMethod.GET, new HttpEntity<>(adminHeaders), JsonNode.class);
        assertEquals("Produto revisado", aprovado.getBody().get("nome").asText());

        ResponseEntity<JsonNode> atividades = restTemplate.exchange(
                "/api/atividades", HttpMethod.GET, new HttpEntity<>(funcionarioHeaders), JsonNode.class);
        assertEquals(HttpStatus.OK, atividades.getStatusCode());
        assertTrue(atividades.getBody().size() > 0);
        atividades.getBody().forEach(atividade -> assertEquals(funcionarioId, atividade.get("usuarioId").asLong()));
        ResponseEntity<JsonNode> notificacoes = restTemplate.exchange(
                "/api/notificacoes", HttpMethod.GET, new HttpEntity<>(funcionarioHeaders), JsonNode.class);
        assertTrue(notificacoes.getBody().toString().contains("SOLICITACAO_APROVADA"));
    }

    @Test
    void contaDesativadaBloqueiaLoginETokenJaEmitido() {
        String adminToken = autenticar("admin@example.com", SENHA_ADMIN, HttpStatus.OK);
        criarFuncionario(adminToken);
        String funcionarioToken = autenticar(EMAIL_FUNCIONARIO, SENHA_FUNCIONARIO, HttpStatus.OK);

        assertEquals(200, status("/api/usuarios/" + usuarioRepository.findByEmailIgnoreCase(EMAIL_FUNCIONARIO)
                        .orElseThrow().getId() + "/status",
                HttpMethod.PATCH, headers(adminToken), Map.of("ativo", false)));
        assertEquals(401, status("/api/produtos", HttpMethod.GET, headers(funcionarioToken), null));
        autenticar(EMAIL_FUNCIONARIO, SENHA_FUNCIONARIO, HttpStatus.FORBIDDEN);
    }

    @Test
    void configuracoesSistemaSaoPersistidasERestritasAoAdministrador() {
        String adminToken = autenticar("admin@example.com", SENHA_ADMIN, HttpStatus.OK);
        criarFuncionario(adminToken);
        HttpHeaders adminHeaders = headers(adminToken);
        HttpHeaders funcionarioHeaders = headers(autenticar(EMAIL_FUNCIONARIO, SENHA_FUNCIONARIO, HttpStatus.OK));
        Map<String, Object> configuracao = Map.of(
                "nomeComercio", "ComÃ©rcio de teste",
                "documento", "12.345.678/0001-90",
                "emailContato", "contato@example.com",
                "telefone", "(11) 5555-0100",
                "estoqueBaixoPadrao", 8,
                "diasAlertaValidade", 14);

        assertEquals(403, status("/api/configuracoes/sistema", HttpMethod.GET, funcionarioHeaders, null));
        assertEquals(403, status("/api/configuracoes/sistema", HttpMethod.PUT, funcionarioHeaders, configuracao));
        assertEquals(200, status("/api/configuracoes/sistema", HttpMethod.PUT, adminHeaders, configuracao));

        ResponseEntity<JsonNode> response = restTemplate.exchange("/api/configuracoes/sistema",
                HttpMethod.GET, new HttpEntity<>(adminHeaders), JsonNode.class);
        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals("ComÃ©rcio de teste", response.getBody().get("nomeComercio").asText());
        assertEquals(8, response.getBody().get("estoqueBaixoPadrao").asInt());
        assertEquals(14, response.getBody().get("diasAlertaValidade").asInt());
    }

    private JsonNode criarFuncionario(String adminToken) {
        ResponseEntity<JsonNode> response = restTemplate.exchange("/api/usuarios", HttpMethod.POST,
                new HttpEntity<>(Map.of("nome", "Operador de teste", "email", EMAIL_FUNCIONARIO,
                        "senha", SENHA_FUNCIONARIO), headers(adminToken)), JsonNode.class);
        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        return response.getBody();
    }

    private long criarProduto(HttpHeaders headers, String nome, String custo, String venda) {
        ResponseEntity<JsonNode> response = restTemplate.exchange("/api/produtos", HttpMethod.POST,
                new HttpEntity<>(Map.of("nome", nome, "custoCompraUnitario", custo,
                        "precoVendaUnitario", venda, "quantidadeEstoque", 10,
                        "estoqueMinimo", 1), headers), JsonNode.class);
        assertEquals(HttpStatus.OK, response.getStatusCode());
        return response.getBody().get("id").asLong();
    }

    private String autenticar(String email, String senha, HttpStatus expected) {
        HttpHeaders requestHeaders = new HttpHeaders();
        requestHeaders.setContentType(MediaType.APPLICATION_JSON);
        ResponseEntity<JsonNode> response = restTemplate.exchange("/api/auth/login", HttpMethod.POST,
                new HttpEntity<>(Map.of("email", email, "senha", senha), requestHeaders), JsonNode.class);
        assertEquals(expected, response.getStatusCode());
        return response.getBody() != null ? response.getBody().path("token").asText() : "";
    }

    private HttpHeaders headers(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        headers.setContentType(MediaType.APPLICATION_JSON);
        return headers;
    }

    private int status(String path, HttpMethod method, HttpHeaders headers, Object body) {
        return restTemplate.exchange(path, method, new HttpEntity<>(body, headers), JsonNode.class)
                .getStatusCode().value();
    }

    private JsonNode encontrarProduto(JsonNode produtos, long id) {
        for (JsonNode produto : produtos) {
            if (produto.path("id").asLong() == id) return produto;
        }
        fail("Produto nÃ£o retornado pela API.");
        return null;
    }
}

