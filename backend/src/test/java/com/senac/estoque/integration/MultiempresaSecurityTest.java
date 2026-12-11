package com.senac.estoque.integration;

import tools.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.core.env.Environment;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import java.util.Map;
import java.util.UUID;
import java.time.LocalDate;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@ActiveProfiles("local")
class MultiempresaSecurityTest {
    private static final String DB = "jdbc:h2:mem:teste-multiempresa;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE";

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> DB);
        registry.add("spring.datasource.username", () -> "sa");
        registry.add("spring.datasource.password", () -> "");
        registry.add("spring.datasource.driver-class-name", () -> "org.h2.Driver");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "create-drop");
        registry.add("ADMIN_EMAIL", () -> "bootstrap@example.test");
        registry.add("ADMIN_PASSWORD", () -> "bootstrap-password-123");
    }

    @Autowired TestRestTemplate http;
    @Autowired Environment environment;
    @Autowired JdbcTemplate jdbcTemplate;

    @BeforeEach
    void clearAuthRateLimitState() {
        jdbcTemplate.update("DELETE FROM auth_rate_limit_state");
    }

    @Test
    void tenantIsRequiredOutsideExplicitBootstrapAndOpenInViewIsDisabled() {
        assertEquals("false", environment.getProperty("spring.jpa.open-in-view"));
        com.senac.estoque.security.TenantContext.clear();
        assertThrows(IllegalStateException.class,
                com.senac.estoque.security.TenantContext::resolveTenantIdentifier);
        com.senac.estoque.security.TenantContext.setBootstrapTenant();
        assertEquals(1L, com.senac.estoque.security.TenantContext.resolveTenantIdentifier());
        com.senac.estoque.security.TenantContext.clear();
        assertThrows(IllegalStateException.class,
                com.senac.estoque.security.TenantContext::resolveTenantIdentifier);
    }

    @Test
    void publicRegistrationCreatesCompanyAndAllTenantQueriesAreIsolated() throws Exception {
        assertEquals(DB, environment.getProperty("spring.datasource.url"));
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String emailA = "tenant-a-" + suffix + "@example.test";
        String emailB = "tenant-b-" + suffix + "@example.test";
        String password = "Strong-password-123!";

        ResponseEntity<JsonNode> registrationA = register("Empresa A " + suffix, emailA, password, password);
        assertEquals(HttpStatus.CREATED, registrationA.getStatusCode());
        assertEquals(HttpStatus.CREATED, register("Empresa B " + suffix, emailB, password, password).getStatusCode());
        ResponseEntity<JsonNode> duplicateRegistration = register("Outra", emailA, password, password);
        assertEquals(HttpStatus.CREATED, duplicateRegistration.getStatusCode());
        assertEquals(registrationA.getBody().path("message").asText(),
                duplicateRegistration.getBody().path("message").asText());
        assertEquals(HttpStatus.BAD_REQUEST, register("Inválida", "invalid-" + suffix + "@example.test", password, "different-password-123!").getStatusCode());

        HttpHeaders a = bearer(login(emailA, password));
        HttpHeaders b = bearer(login(emailB, password));
        assertEquals("Empresa A " + suffix, get("/api/auth/me", a).path("nomeEmpresa").asText());

        ResponseEntity<JsonNode> categoryResponse = request("/api/categorias", HttpMethod.POST,
                Map.of("nome", "Categoria comum"), a);
        assertEquals(HttpStatus.OK, categoryResponse.getStatusCode());
        long categoryA = categoryResponse.getBody().path("id").asLong();
        long productA = createProduct(a, categoryA);
        long productB = createProduct(b, null);
        assertNotEquals(productA, productB);

        ExecutorService requests = Executors.newFixedThreadPool(4);
        try {
            for (int i = 0; i < 10; i++) {
                var aOwn = requests.submit(() -> get("/api/produtos", a).size());
                var bOwn = requests.submit(() -> get("/api/produtos", b).size());
                var aCross = requests.submit(() -> request("/api/produtos/" + productB,
                        HttpMethod.GET, null, a).getStatusCode());
                var bCross = requests.submit(() -> request("/api/produtos/" + productA,
                        HttpMethod.GET, null, b).getStatusCode());
                assertEquals(1, aOwn.get(10, TimeUnit.SECONDS));
                assertEquals(1, bOwn.get(10, TimeUnit.SECONDS));
                assertEquals(HttpStatus.NOT_FOUND, aCross.get(10, TimeUnit.SECONDS));
                assertEquals(HttpStatus.NOT_FOUND, bCross.get(10, TimeUnit.SECONDS));
            }
        } finally {
            requests.shutdownNow();
        }

        assertEquals(1, get("/api/produtos", a).size());
        assertEquals(1, get("/api/produtos", b).size());
        assertEquals(1, get("/api/categorias", a).size());
        assertEquals(0, get("/api/categorias", b).size());
        assertEquals(HttpStatus.NOT_FOUND, request("/api/produtos/" + productB, HttpMethod.GET, null, a).getStatusCode());
        assertEquals(HttpStatus.NOT_FOUND, request("/api/produtos/" + productB, HttpMethod.PUT,
                Map.of("nome", "Tentativa", "custoCompraUnitario", "1.00", "precoVendaUnitario", "2.00", "quantidadeEstoque", 1), a).getStatusCode());
        assertEquals(HttpStatus.NOT_FOUND, request("/api/produtos/" + productB, HttpMethod.DELETE, null, a).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, request("/api/produtos", HttpMethod.POST,
                Map.of("nome", "Categoria indevida", "custoCompraUnitario", "1.00", "precoVendaUnitario", "2.00", "quantidadeEstoque", 1, "estoqueMinimo", 0, "categoriaId", categoryA), b).getStatusCode());

        String employeeEmail = "employee-" + suffix + "@example.test";
        assertEquals(HttpStatus.CREATED, request("/api/usuarios", HttpMethod.POST,
                Map.of("nome", "Funcionário B", "email", employeeEmail, "senha", password), b).getStatusCode());
        assertEquals(0, get("/api/usuarios", a).size());
        assertEquals(1, get("/api/usuarios", b).size());

        ResponseEntity<JsonNode> movementA = request("/api/movimentacoes", HttpMethod.POST,
                Map.of("produtoId", productA, "tipo", "SAIDA", "motivo", "PERDA", "quantidade", 1), a);
        ResponseEntity<JsonNode> movementB = request("/api/movimentacoes", HttpMethod.POST,
                Map.of("produtoId", productB, "tipo", "ENTRADA", "motivo", "AJUSTE", "quantidade", 1), b);
        assertEquals(HttpStatus.OK, movementA.getStatusCode());
        assertEquals(HttpStatus.OK, movementB.getStatusCode());
        assertEquals(1, get("/api/movimentacoes", a).size());
        assertEquals(1, get("/api/movimentacoes", b).size());
        assertEquals(1, get("/api/notificacoes", a).size());

        Map<String, Object> settings = Map.of("nomeComercio", "Configuração exclusiva A",
                "estoqueBaixoPadrao", 6, "diasAlertaValidade", 20);
        assertEquals(HttpStatus.OK, request("/api/configuracoes/sistema", HttpMethod.PUT, settings, a).getStatusCode());
        assertEquals("Configuração exclusiva A", get("/api/configuracoes/sistema", a).path("nomeComercio").asText());
        assertNotEquals("Configuração exclusiva A", get("/api/configuracoes/sistema", b).path("nomeComercio").asText());
        LocalDate today = LocalDate.now();
        JsonNode financialA = get("/api/relatorios/financeiro?inicio=" + today + "&fim=" + today, a);
        JsonNode financialB = get("/api/relatorios/financeiro?inicio=" + today + "&fim=" + today, b);
        assertEquals(1, financialA.path("quantidadePerdida").asInt());
        assertEquals(0, financialB.path("quantidadePerdida").asInt());

        String employeeToken = login(employeeEmail, password);
        HttpHeaders employeeB = bearer(employeeToken);
        JsonNode employeeMovements = get("/api/movimentacoes", employeeB);
        assertEquals(1, employeeMovements.size());
        assertEquals(movementB.getBody().path("id").asLong(), employeeMovements.get(0).path("id").asLong());
        assertNotEquals(movementA.getBody().path("id").asLong(), employeeMovements.get(0).path("id").asLong());
        assertTrue(employeeMovements.get(0).path("custoCompraUnitarioSnapshot").isNull());
        assertTrue(employeeMovements.get(0).path("precoVendaUnitarioSnapshot").isNull());

        JsonNode adminMovementsB = get("/api/movimentacoes", b);
        assertEquals(1, adminMovementsB.size());
        assertEquals(0, new java.math.BigDecimal("1.00").compareTo(
                new java.math.BigDecimal(adminMovementsB.get(0).path("custoCompraUnitarioSnapshot").asText())));
        assertEquals(0, new java.math.BigDecimal("2.00").compareTo(
                new java.math.BigDecimal(adminMovementsB.get(0).path("precoVendaUnitarioSnapshot").asText())));

        assertEquals(HttpStatus.OK, request("/api/solicitacoes-produto", HttpMethod.POST,
                Map.of("produtoId", productB, "tipo", "AUTORIZACAO_EDICAO", "justificativa", "Preciso corrigir dados"), employeeB).getStatusCode());
        assertEquals(0, get("/api/solicitacoes-produto", a).size());
        assertEquals(1, get("/api/solicitacoes-produto", b).size());
        assertEquals(1, get("/api/notificacoes", b).size());
        assertTrue(get("/api/atividades", a).size() > 0);
        assertTrue(get("/api/atividades", b).size() > 0);
    }

    private ResponseEntity<JsonNode> register(String company, String email, String password, String confirmation) {
        return request("/api/auth/cadastro-administrador", HttpMethod.POST,
                Map.of("nome", "Administrador " + company, "nomeEmpresa", company, "email", email,
                        "senha", password, "confirmarSenha", confirmation), new HttpHeaders());
    }

    private String login(String email, String password) {
        ResponseEntity<JsonNode> response = request("/api/auth/login", HttpMethod.POST,
                Map.of("email", email, "senha", password), new HttpHeaders());
        assertEquals(HttpStatus.OK, response.getStatusCode(), String.valueOf(response.getBody()));
        assertFalse(response.getBody().has("token"), "JWT must not be exposed in JSON");
        return AuthCookieTestSupport.authCookieValue(response.getHeaders());
    }

    private long createProduct(HttpHeaders headers, Long categoryId) {
        Map<String, Object> body = new java.util.HashMap<>();
        body.put("nome", "Produto igual entre empresas");
        body.put("custoCompraUnitario", "1.00");
        body.put("precoVendaUnitario", "2.00");
        body.put("quantidadeEstoque", 4);
        body.put("estoqueMinimo", 1);
        if (categoryId != null) body.put("categoriaId", categoryId);
        ResponseEntity<JsonNode> response = request("/api/produtos", HttpMethod.POST, body, headers);
        assertEquals(HttpStatus.OK, response.getStatusCode());
        return response.getBody().path("id").asLong();
    }

    private JsonNode get(String path, HttpHeaders headers) {
        ResponseEntity<JsonNode> response = request(path, HttpMethod.GET, null, headers);
        assertEquals(HttpStatus.OK, response.getStatusCode());
        return response.getBody();
    }

    private ResponseEntity<JsonNode> request(String path, HttpMethod method, Object body, HttpHeaders headers) {
        HttpHeaders requestHeaders = new HttpHeaders();
        requestHeaders.putAll(headers);
        requestHeaders.setContentType(MediaType.APPLICATION_JSON);
        if (method != HttpMethod.GET && method != HttpMethod.HEAD && method != HttpMethod.OPTIONS) {
            AuthCookieTestSupport.ensureCsrf(http, requestHeaders);
        }
        return http.exchange(path, method, new HttpEntity<>(body, requestHeaders), JsonNode.class);
    }

    private HttpHeaders bearer(String token) {
        return AuthCookieTestSupport.authenticatedHeaders(http, token);
    }
}
