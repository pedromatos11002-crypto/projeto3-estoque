package com.senac.estoque.integration;

import org.junit.jupiter.api.Test;
import org.flywaydb.core.Flyway;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.beans.factory.annotation.Autowired;
import com.senac.estoque.model.Categoria;
import com.senac.estoque.model.Movimentacao;
import com.senac.estoque.model.Produto;
import com.senac.estoque.model.SolicitacaoProduto;
import com.senac.estoque.repository.CategoriaRepository;
import com.senac.estoque.repository.MovimentacaoRepository;
import com.senac.estoque.repository.ProdutoRepository;
import com.senac.estoque.repository.SolicitacaoProdutoRepository;
import com.senac.estoque.repository.UsuarioRepository;
import com.senac.estoque.security.TenantContext;
import com.senac.estoque.service.CategoriaService;
import com.senac.estoque.service.ProdutoService;
import com.senac.estoque.service.SolicitacaoProdutoService;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

@SpringBootTest
class FlywaySchemaValidationTest {
    private static final String DB = "jdbc:h2:mem:flyway-schema-validation;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE";

    @Autowired
    private Flyway flyway;
    @Autowired private CategoriaRepository categoriaRepository;
    @Autowired private ProdutoRepository produtoRepository;
    @Autowired private MovimentacaoRepository movimentacaoRepository;
    @Autowired private SolicitacaoProdutoRepository solicitacaoRepository;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private ProdutoService produtoService;
    @Autowired private CategoriaService categoriaService;
    @Autowired private SolicitacaoProdutoService solicitacaoService;

    @DynamicPropertySource
    static void configureDisposableDatabase(DynamicPropertyRegistry registry) {
        if ("true".equalsIgnoreCase(System.getenv("TEST_POSTGRES"))) {
            String schema = "integrity_test_" + java.util.UUID.randomUUID().toString().replace("-", "");
            String url = "jdbc:postgresql://127.0.0.1:5433/estoque_validacao?currentSchema=" + schema;
            String password = System.getenv("TEST_POSTGRES_PASSWORD");

            registry.add("spring.datasource.url", () -> url);
            registry.add("spring.datasource.username", () -> "estoque_teste");
            registry.add("spring.datasource.password", () -> password);
            registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
            registry.add("spring.jpa.properties.hibernate.dialect", () -> "org.hibernate.dialect.PostgreSQLDialect");
            registry.add("spring.flyway.schemas", () -> schema);
            registry.add("spring.flyway.default-schema", () -> schema);
            registry.add("spring.flyway.create-schemas", () -> "true");
        } else {
            registry.add("spring.datasource.url", () -> DB);
            registry.add("spring.datasource.username", () -> "sa");
            registry.add("spring.datasource.password", () -> "");
            registry.add("spring.datasource.driver-class-name", () -> "org.h2.Driver");
            registry.add("spring.jpa.properties.hibernate.dialect", () -> "org.hibernate.dialect.H2Dialect");
        }
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add("spring.flyway.baseline-on-migrate", () -> "false");
        registry.add("ADMIN_EMAIL", () -> "flyway-test@example.test");
        registry.add("ADMIN_PASSWORD", () -> "Flyway-test-password-123!");
        registry.add("JWT_SECRET", () -> "test-only-jwt-secret-with-at-least-32-bytes");
    }

    @Test
    void versionedSchemaSupportsHibernateValidation() {
        assertEquals("6", flyway.info().current().getVersion().getVersion());
    }

    @Test
    void productAndCategoryDeletionKeepHistoricalRowsAndClearOnlyTheirReferences() {
        TenantContext.set(1L);
        try {
            var admin = usuarioRepository.findByEmailIgnoreCase("flyway-test@example.test").orElseThrow();
            Categoria category = new Categoria();
            category.setNome("Categoria de exclusão");
            category = categoriaRepository.save(category);

            Produto product = new Produto();
            product.setNome("Produto histórico");
            product.setCategoriaId(category.getId());
            product = produtoRepository.save(product);
            Long productId = product.getId();

            Movimentacao movement = new Movimentacao();
            movement.setProdutoId(productId);
            movement.setNomeProdutoSnapshot("Produto histórico");
            movement.setData(LocalDateTime.now());
            movement = movimentacaoRepository.save(movement);
            Long movementId = movement.getId();

            SolicitacaoProduto request = new SolicitacaoProduto();
            request.setFuncionarioId(admin.getId());
            request.setNomeFuncionario(admin.getNome());
            request.setProdutoId(productId);
            request.setNomeProduto("Produto histórico");
            request.setTipo("EXCLUSAO");
            request.setJustificativa("Teste de integridade");
            request.setStatus("PENDENTE");
            request.setDataHora(LocalDateTime.now());
            request = solicitacaoRepository.save(request);
            Long requestId = request.getId();

            produtoService.excluir(productId);

            assertNull(produtoRepository.findById(productId).orElse(null));
            assertNull(movimentacaoRepository.findById(movementId).orElseThrow().getProdutoId());
            assertEquals("Produto histórico", movimentacaoRepository.findById(movementId).orElseThrow().getNomeProdutoSnapshot());
            assertNull(solicitacaoRepository.findById(requestId).orElseThrow().getProdutoId());
            assertEquals("Produto histórico", solicitacaoRepository.findById(requestId).orElseThrow().getNomeProduto());

            Produto approvalProduct = new Produto();
            approvalProduct.setNome("Produto excluído por solicitação");
            approvalProduct = produtoRepository.save(approvalProduct);
            Movimentacao approvalMovement = new Movimentacao();
            approvalMovement.setProdutoId(approvalProduct.getId());
            approvalMovement.setNomeProdutoSnapshot(approvalProduct.getNome());
            approvalMovement.setData(LocalDateTime.now());
            approvalMovement = movimentacaoRepository.save(approvalMovement);
            SolicitacaoProduto deletionRequest = new SolicitacaoProduto();
            deletionRequest.setFuncionarioId(admin.getId());
            deletionRequest.setNomeFuncionario(admin.getNome());
            deletionRequest.setProdutoId(approvalProduct.getId());
            deletionRequest.setNomeProduto(approvalProduct.getNome());
            deletionRequest.setTipo("EXCLUSAO");
            deletionRequest.setJustificativa("Exclusão aprovada");
            deletionRequest.setStatus("PENDENTE");
            deletionRequest.setDataHora(LocalDateTime.now());
            deletionRequest = solicitacaoRepository.save(deletionRequest);

            solicitacaoService.decidir(deletionRequest.getId(), admin.getId(), "APROVADA", null);

            assertNull(produtoRepository.findById(approvalProduct.getId()).orElse(null));
            assertNull(movimentacaoRepository.findById(approvalMovement.getId()).orElseThrow().getProdutoId());
            assertNull(solicitacaoRepository.findById(deletionRequest.getId()).orElseThrow().getProdutoId());

            Produto categorized = new Produto();
            categorized.setNome("Produto sem categoria após exclusão");
            categorized.setCategoriaId(category.getId());
            categorized = produtoRepository.save(categorized);
            SolicitacaoProduto categoryRequest = new SolicitacaoProduto();
            categoryRequest.setFuncionarioId(admin.getId());
            categoryRequest.setNomeFuncionario(admin.getNome());
            categoryRequest.setProdutoId(categorized.getId());
            categoryRequest.setNomeProduto(categorized.getNome());
            categoryRequest.setTipo("ALTERACAO");
            categoryRequest.setJustificativa("Categoria proposta");
            categoryRequest.setStatus("PENDENTE");
            categoryRequest.setDataHora(LocalDateTime.now());
            categoryRequest.setCategoriaIdProposta(category.getId());
            categoryRequest = solicitacaoRepository.save(categoryRequest);
            Long categoryRequestId = categoryRequest.getId();

            categoriaService.excluir(category.getId());

            assertNull(produtoRepository.findById(categorized.getId()).orElseThrow().getCategoriaId());
            assertNull(solicitacaoRepository.findById(categoryRequestId).orElseThrow().getCategoriaIdProposta());
        } finally {
            TenantContext.clear();
        }
    }
}
