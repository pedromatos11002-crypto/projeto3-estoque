package com.senac.estoque.integration;

import tools.jackson.databind.JsonNode;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.core.env.Environment;
import org.springframework.core.io.ByteArrayResource;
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

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@ActiveProfiles("local")
class RelatorioUploadSecurityTest {
    private static final String DB = "jdbc:h2:mem:teste-upload-relatorio;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE";
    private static final String ADMIN_EMAIL = "pdf-admin@example.test";
    private static final String ADMIN_PASSWORD = "PDF-admin-password-123!";

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> DB);
        registry.add("spring.datasource.username", () -> "sa");
        registry.add("spring.datasource.password", () -> "");
        registry.add("spring.datasource.driver-class-name", () -> "org.h2.Driver");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "create-drop");
        registry.add("ADMIN_EMAIL", () -> ADMIN_EMAIL);
        registry.add("ADMIN_PASSWORD", () -> ADMIN_PASSWORD);
    }

    @Autowired TestRestTemplate http;
    @Autowired Environment environment;
    @Autowired JdbcTemplate jdbcTemplate;

    @BeforeEach
    void clearAuthRateLimitState() {
        jdbcTemplate.update("DELETE FROM auth_rate_limit_state");
    }

    @Test
    void acceptsParsedPdfAndSanitizesStoredAndDownloadFilename() throws Exception {
        assertEquals(DB, environment.getProperty("spring.datasource.url"));
        HttpHeaders admin = adminHeaders();
        byte[] pdf = validPdf();

        ResponseEntity<JsonNode> saved = upload(admin, "relatorio.pdf", "application/pdf", pdf,
                "../../RelatÃ³rio\r\nX-Evil: injected");
        assertEquals(200, saved.getStatusCode().value(), String.valueOf(saved.getBody()));
        String safeName = saved.getBody().path("nome").asText();
        assertTrue(safeName.endsWith(".pdf"));
        assertFalse(safeName.contains("/"));
        assertFalse(safeName.contains("\\"));
        assertFalse(safeName.contains("\r"));
        assertFalse(safeName.contains("\n"));
        assertTrue(safeName.length() <= 120);

        long id = saved.getBody().path("id").asLong();
        ResponseEntity<byte[]> downloaded = http.exchange("/api/relatorios/" + id + "/download",
                HttpMethod.GET, new HttpEntity<>(admin), byte[].class);
        assertEquals(200, downloaded.getStatusCode().value());
        assertEquals(MediaType.APPLICATION_PDF, downloaded.getHeaders().getContentType());
        assertEquals(pdf.length, downloaded.getBody().length);
        assertEquals("nosniff", downloaded.getHeaders().getFirst("X-Content-Type-Options"));
        assertEquals("no-store", downloaded.getHeaders().getCacheControl());
        String disposition = downloaded.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION);
        assertNotNull(disposition);
        assertFalse(disposition.contains("\r"));
        assertFalse(disposition.contains("\n"));
    }

    @Test
    void rejectsWrongExtensionMimeAndMalformedOrDisguisedPdf() throws Exception {
        HttpHeaders admin = adminHeaders();
        byte[] validPdf = validPdf();

        assertEquals(400, upload(admin, "relatorio.txt", "application/pdf", validPdf, "extensao")
                .getStatusCode().value());
        assertEquals(400, upload(admin, "relatorio.pdf", "text/plain", validPdf, "mime")
                .getStatusCode().value());
        assertEquals(400, upload(admin, "disfarcado.pdf", "application/pdf",
                "<html>not a PDF</html>".getBytes(java.nio.charset.StandardCharsets.UTF_8), "disfarcado")
                .getStatusCode().value());
        assertEquals(400, upload(admin, "corrompido.pdf", "application/pdf",
                "%PDF-1.7\nnot a valid document\n%%EOF".getBytes(java.nio.charset.StandardCharsets.US_ASCII), "corrompido")
                .getStatusCode().value());
        Path tempDirectory = Path.of(System.getProperty("java.io.tmpdir"));
        Set<String> before = temporaryPdfFiles(tempDirectory);
        assertEquals(400, upload(admin, "falha-parser.pdf", "application/pdf",
                "%PDF-1.7\nnot a valid document\n%%EOF".getBytes(java.nio.charset.StandardCharsets.US_ASCII), "falha-parser")
                .getStatusCode().value());
        assertEquals(before, temporaryPdfFiles(tempDirectory),
                "Temporary PDF files must be removed when parsing fails");
    }

    @Test
    void limitsPdfUploadFrequencyPerAdministratorWithClearResponse() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String email = "pdf-rate-" + suffix + "@example.test";
        HttpHeaders registrationHeaders = AuthCookieTestSupport.csrfHeaders(http);
        ResponseEntity<JsonNode> registration = http.exchange("/api/auth/cadastro-administrador", HttpMethod.POST,
                new HttpEntity<>(Map.of("nome", "PDF Rate Admin", "nomeEmpresa", "PDF Rate " + suffix,
                        "email", email, "senha", "Pdf-rate-password-123!",
                        "confirmarSenha", "Pdf-rate-password-123!"), registrationHeaders), JsonNode.class);
        assertEquals(201, registration.getStatusCode().value());
        HttpHeaders admin = AuthCookieTestSupport.authenticatedHeaders(http,
                AuthCookieTestSupport.authCookieValue(AuthCookieTestSupport.login(
                        http, email, "Pdf-rate-password-123!").getHeaders()));

        for (int i = 1; i <= 10; i++) {
            assertEquals(200, upload(admin, "relatorio-" + i + ".pdf", "application/pdf",
                    validPdf(), "relatorio-rate-" + i).getStatusCode().value());
        }
        ResponseEntity<JsonNode> limited = upload(admin, "relatorio-11.pdf", "application/pdf",
                validPdf(), "relatorio-rate-11");
        assertEquals(429, limited.getStatusCode().value());
        String message = limited.getBody().path("message").asText();
        assertTrue(message.contains("Limite"));
        assertFalse(message.contains("exception"));
        assertFalse(message.contains("java."));
    }

    @Test
    void rejectsUploadsLargerThanTenMegabytes() {
        HttpHeaders admin = adminHeaders();
        byte[] oversized = new byte[10 * 1024 * 1024 + 1];
        ResponseEntity<JsonNode> response = upload(admin, "grande.pdf", "application/pdf", oversized, "grande");
        assertEquals(413, response.getStatusCode().value());
        assertTrue(response.getBody().path("message").asText().contains("10 MB"));
    }

    @Test
    void keepsReportListingDownloadAndDeletionRestrictedByRoleAndTenant() throws Exception {
        HttpHeaders adminA = adminHeaders();
        JsonNode existingReports = http.exchange("/api/relatorios", HttpMethod.GET,
                new HttpEntity<>(adminA), JsonNode.class).getBody();
        int initialReportCount = existingReports == null ? 0 : existingReports.size();
        ResponseEntity<JsonNode> saved = upload(adminA, "empresa-a.pdf", "application/pdf", validPdf(), "empresa-a");
        assertEquals(200, saved.getStatusCode().value());
        long reportId = saved.getBody().path("id").asLong();

        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String employeeEmail = "pdf-employee-" + suffix + "@example.test";
        ResponseEntity<JsonNode> employeeCreated = http.exchange("/api/usuarios", HttpMethod.POST,
                new HttpEntity<>(Map.of("nome", "FuncionÃ¡rio PDF", "email", employeeEmail,
                        "senha", "Employee-pdf-password-123!", "permissoes", List.of()), adminA), JsonNode.class);
        assertEquals(201, employeeCreated.getStatusCode().value());
        HttpHeaders employee = AuthCookieTestSupport.authenticatedHeaders(http,
                AuthCookieTestSupport.authCookieValue(AuthCookieTestSupport.login(
                        http, employeeEmail, "Employee-pdf-password-123!").getHeaders()));
        assertEquals(403, http.exchange("/api/relatorios", HttpMethod.GET,
                new HttpEntity<>(employee), JsonNode.class).getStatusCode().value());
        assertEquals(403, upload(employee, "negado.pdf", "application/pdf", validPdf(), "negado")
                .getStatusCode().value());

        HttpHeaders registrationHeaders = AuthCookieTestSupport.csrfHeaders(http);
        String companyBEmail = "pdf-company-b-" + suffix + "@example.test";
        ResponseEntity<JsonNode> registration = http.exchange("/api/auth/cadastro-administrador", HttpMethod.POST,
                new HttpEntity<>(Map.of("nome", "Admin B", "nomeEmpresa", "Empresa PDF B " + suffix,
                        "email", companyBEmail, "senha", "Company-pdf-password-123!",
                        "confirmarSenha", "Company-pdf-password-123!"), registrationHeaders), JsonNode.class);
        assertEquals(201, registration.getStatusCode().value());
        String companyBToken = AuthCookieTestSupport.authCookieValue(
                AuthCookieTestSupport.login(http, companyBEmail, "Company-pdf-password-123!").getHeaders());
        HttpHeaders adminB = AuthCookieTestSupport.authenticatedHeaders(http, companyBToken);

        JsonNode companyBReports = http.exchange("/api/relatorios", HttpMethod.GET,
                new HttpEntity<>(adminB), JsonNode.class).getBody();
        assertNotNull(companyBReports);
        assertEquals(0, companyBReports.size());
        assertEquals(400, http.exchange("/api/relatorios/" + reportId + "/download", HttpMethod.GET,
                new HttpEntity<>(adminB), byte[].class).getStatusCode().value());
        assertEquals(400, http.exchange("/api/relatorios/" + reportId, HttpMethod.DELETE,
                new HttpEntity<>(adminB), String.class).getStatusCode().value());

        JsonNode companyAReports = http.exchange("/api/relatorios", HttpMethod.GET,
                new HttpEntity<>(adminA), JsonNode.class).getBody();
        assertEquals(initialReportCount + 1, companyAReports.size(),
                "Cross-tenant deletion must leave the owner's report intact");
    }

    private HttpHeaders adminHeaders() {
        ResponseEntity<JsonNode> login = AuthCookieTestSupport.login(http, ADMIN_EMAIL, ADMIN_PASSWORD);
        assertEquals(200, login.getStatusCode().value(), String.valueOf(login.getBody()));
        return AuthCookieTestSupport.authenticatedHeaders(http,
                AuthCookieTestSupport.authCookieValue(login.getHeaders()));
    }

    private ResponseEntity<JsonNode> upload(HttpHeaders authentication, String originalFilename,
                                            String contentType, byte[] bytes, String displayName) {
        ByteArrayResource resource = new ByteArrayResource(bytes) {
            @Override
            public String getFilename() {
                return originalFilename;
            }
        };
        HttpHeaders fileHeaders = new HttpHeaders();
        fileHeaders.setContentType(MediaType.parseMediaType(contentType));
        MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        form.add("arquivo", new HttpEntity<>(resource, fileHeaders));
        form.add("nome", displayName);

        HttpHeaders requestHeaders = new HttpHeaders();
        requestHeaders.putAll(authentication);
        requestHeaders.setContentType(MediaType.MULTIPART_FORM_DATA);
        return http.exchange("/api/relatorios", HttpMethod.POST,
                new HttpEntity<>(form, requestHeaders), JsonNode.class);
    }

    private byte[] validPdf() throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (PDDocument document = new PDDocument()) {
            document.addPage(new PDPage());
            document.save(output);
        }
        return output.toByteArray();
    }

    private Set<String> temporaryPdfFiles(Path directory) throws IOException {
        try (var files = Files.list(directory)) {
            return files.map(path -> path.getFileName().toString())
                    .filter(name -> name.startsWith("estoque-pdf-") && name.endsWith(".pdf"))
                    .collect(Collectors.toSet());
        }
    }
}
