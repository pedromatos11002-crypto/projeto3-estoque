package com.senac.estoque.integration;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.junit.jupiter.api.Test;
import java.sql.DriverManager;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MultiempresaMigrationTest {
    @Test
    void freshDatabaseAppliesAllVersionedMigrations() {
        String url = "jdbc:h2:mem:migracao-completa-" + UUID.randomUUID()
                + ";DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE";
        Flyway flyway = Flyway.configure().dataSource(url, "sa", "").load();

        var result = flyway.migrate();

        assertEquals(5, result.migrationsExecuted);
        assertEquals("5", flyway.info().current().getVersion().getVersion());
    }

    @Test
    void versionFiveRejectsCrossCompanyForeignKeyAssociations() throws Exception {
        String url = "jdbc:h2:mem:fk-tenant-" + UUID.randomUUID()
                + ";DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE";
        Flyway.configure().dataSource(url, "sa", "").load().migrate();

        try (var connection = DriverManager.getConnection(url, "sa", "")) {
            execute(connection, "INSERT INTO empresas (id, nome) VALUES (2, 'Empresa B')");
            long usuarioA = insertUser(connection, 1, "user-a-" + UUID.randomUUID());
            long usuarioB = insertUser(connection, 2, "user-b-" + UUID.randomUUID());
            long categoriaA = insertCategory(connection, 1, "Categoria A");
            long categoriaB = insertCategory(connection, 2, "Categoria B");
            long produtoA = insertProduct(connection, 1, categoriaA, "Produto A");
            long produtoB = insertProduct(connection, 2, categoriaB, "Produto B");

            assertConstraintViolation(connection, "INSERT INTO produtos (empresa_id, nome, categoria_id) VALUES (?, 'Inválido', ?)", 1, categoriaB);
            assertConstraintViolation(connection, "INSERT INTO movimentacoes (empresa_id, produto_id, usuario_id, tipo) VALUES (?, ?, ?, 'ENTRADA')", 1, produtoB, usuarioA);
            assertConstraintViolation(connection, "INSERT INTO movimentacoes (empresa_id, produto_id, usuario_id, tipo) VALUES (?, ?, ?, 'ENTRADA')", 1, produtoA, usuarioB);

            String solicitacaoSql = "INSERT INTO solicitacoes_produto (empresa_id, funcionario_id, nome_funcionario, "
                    + "produto_id, nome_produto, tipo, justificativa, status, data_hora, administrador_id, categoria_id_proposta) "
                    + "VALUES (?, ?, 'Funcionário', ?, 'Produto', 'ALTERACAO', 'Teste', 'PENDENTE', CURRENT_TIMESTAMP, ?, ?)";
            assertConstraintViolation(connection, solicitacaoSql, 1, usuarioB, produtoA, usuarioA, categoriaA);
            assertConstraintViolation(connection, solicitacaoSql, 1, usuarioA, produtoB, usuarioA, categoriaA);
            assertConstraintViolation(connection, solicitacaoSql, 1, usuarioA, produtoA, usuarioB, categoriaA);
            assertConstraintViolation(connection, solicitacaoSql, 1, usuarioA, produtoA, usuarioA, categoriaB);

            assertConstraintViolation(connection, "INSERT INTO notificacoes (empresa_id, usuario_id, tipo, titulo, descricao, data_hora) "
                    + "VALUES (?, ?, 'TESTE', 'Teste', 'Teste', CURRENT_TIMESTAMP)", 1, usuarioB);
            assertConstraintViolation(connection, "INSERT INTO auditoria_atividades (empresa_id, usuario_id, nome_usuario, perfil, operacao, registro_tipo, descricao, data_hora) "
                    + "VALUES (?, ?, 'Usuário', 'ADMIN', 'TESTE', 'TESTE', 'Teste', CURRENT_TIMESTAMP)", 1, usuarioB);
        }
    }

    @Test
    void versionFiveAbortsOnExistingCrossCompanyDataWithoutChangingIt() throws Exception {
        String url = "jdbc:h2:mem:fk-preflight-" + UUID.randomUUID()
                + ";DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE";
        Flyway beforeV5 = Flyway.configure().dataSource(url, "sa", "").target("4").load();
        beforeV5.migrate();
        try (var connection = DriverManager.getConnection(url, "sa", "")) {
            execute(connection, "INSERT INTO empresas (id, nome) VALUES (2, 'Empresa B')");
            long categoriaB = insertCategory(connection, 2, "Categoria B");
            execute(connection, "INSERT INTO produtos (empresa_id, nome, categoria_id) VALUES (1, 'Produto inconsistente', "
                    + categoriaB + ")");
        }

        FlywayException failure = assertThrows(FlywayException.class,
                () -> Flyway.configure().dataSource(url, "sa", "").target("5").load().migrate());
        assertTrue(failure.getMessage().contains("V5 cancelada"));

        try (var connection = DriverManager.getConnection(url, "sa", "");
             var statement = connection.createStatement();
             var rows = statement.executeQuery("SELECT COUNT(*) FROM produtos WHERE nome = 'Produto inconsistente'")) {
            assertTrue(rows.next());
            assertEquals(1, rows.getInt(1));
        }
        try (var connection = DriverManager.getConnection(url, "sa", "");
             var statement = connection.createStatement();
             var rows = statement.executeQuery("SELECT COUNT(*) FROM \"flyway_schema_history\" "
                     + "WHERE \"version\" = '5' AND \"success\" = TRUE")) {
            assertTrue(rows.next());
            assertEquals(0, rows.getInt(1));
        }
    }

    @Test
    void versionFourKeepsPdfBytesInH2() throws Exception {
        String url = "jdbc:h2:mem:migracao-pdf-" + UUID.randomUUID()
                + ";DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE";
        Flyway flywayV3 = Flyway.configure().dataSource(url, "sa", "").target("3").load();
        flywayV3.migrate();
        byte[] pdfBytes = new byte[]{37, 80, 68, 70, 45, 49, 46, 55, 0, 1, 2, 3};

        try (var connection = DriverManager.getConnection(url, "sa", "");
             var statement = connection.prepareStatement("INSERT INTO relatorios "
                     + "(empresa_id, nome, data_geracao, mime_type, tamanho_bytes, conteudo_pdf) "
                     + "VALUES (1, 'preservado.pdf', CURRENT_TIMESTAMP, 'application/pdf', ?, ?)")) {
            statement.setLong(1, pdfBytes.length);
            statement.setBytes(2, pdfBytes);
            statement.executeUpdate();
        }

        Flyway.configure().dataSource(url, "sa", "").target("4").load().migrate();

        try (var connection = DriverManager.getConnection(url, "sa", "");
             var statement = connection.createStatement();
             var rows = statement.executeQuery("SELECT conteudo_pdf FROM relatorios WHERE nome = 'preservado.pdf'")) {
            assertTrue(rows.next());
            org.junit.jupiter.api.Assertions.assertArrayEquals(pdfBytes, rows.getBytes(1));
        }
    }

    @Test
    void versionThreeAssignsExistingRowsWithoutRemovingThem() throws Exception {
        String url = "jdbc:h2:mem:migracao-multiempresa-" + UUID.randomUUID()
                + ";DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE";
        Flyway.configure().dataSource(url, "sa", "").target("2").load().migrate();

        try (var connection = DriverManager.getConnection(url, "sa", "");
             var statement = connection.createStatement()) {
            statement.executeUpdate("INSERT INTO categorias (id, nome) VALUES (41, 'Categoria preservada')");
            statement.executeUpdate("INSERT INTO produtos (id, nome, quantidade_estoque, categoria_id) "
                    + "VALUES (51, 'Produto preservado', 7, 41)");
        }

        Flyway.configure().dataSource(url, "sa", "").target("3").load().migrate();

        try (var connection = DriverManager.getConnection(url, "sa", "");
             var statement = connection.createStatement();
             var rows = statement.executeQuery("SELECT p.nome, p.quantidade_estoque, p.empresa_id, c.empresa_id "
                     + "FROM produtos p JOIN categorias c ON c.id = p.categoria_id WHERE p.id = 51")) {
            assertTrue(rows.next());
            assertEquals("Produto preservado", rows.getString("nome"));
            assertEquals(7, rows.getInt("quantidade_estoque"));
            assertEquals(1, rows.getLong("empresa_id"));
            assertEquals(1, rows.getLong(4));
        }
    }

    private long insertUser(java.sql.Connection connection, long empresaId, String email) throws Exception {
        try (var statement = connection.prepareStatement("INSERT INTO usuarios (nome, email, senha, perfil, ativo, empresa_id) "
                + "VALUES ('Teste', ?, 'senha', 'FUNCIONARIO', TRUE, ?)", java.sql.Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, email + "@example.test");
            statement.setLong(2, empresaId);
            statement.executeUpdate();
            try (var keys = statement.getGeneratedKeys()) {
                assertTrue(keys.next());
                return keys.getLong(1);
            }
        }
    }

    private long insertCategory(java.sql.Connection connection, long empresaId, String name) throws Exception {
        try (var statement = connection.prepareStatement("INSERT INTO categorias (nome, empresa_id) VALUES (?, ?)",
                java.sql.Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, name);
            statement.setLong(2, empresaId);
            statement.executeUpdate();
            try (var keys = statement.getGeneratedKeys()) {
                assertTrue(keys.next());
                return keys.getLong(1);
            }
        }
    }

    private long insertProduct(java.sql.Connection connection, long empresaId, long categoriaId, String name) throws Exception {
        try (var statement = connection.prepareStatement("INSERT INTO produtos (nome, categoria_id, empresa_id) VALUES (?, ?, ?)",
                java.sql.Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, name);
            statement.setLong(2, categoriaId);
            statement.setLong(3, empresaId);
            statement.executeUpdate();
            try (var keys = statement.getGeneratedKeys()) {
                assertTrue(keys.next());
                return keys.getLong(1);
            }
        }
    }

    private void assertConstraintViolation(java.sql.Connection connection, String sql, Object... values) {
        assertThrows(java.sql.SQLException.class, () -> execute(connection, sql, values));
    }

    private void execute(java.sql.Connection connection, String sql, Object... values) throws Exception {
        try (var statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < values.length; i++) {
                statement.setObject(i + 1, values[i]);
            }
            statement.executeUpdate();
        }
    }
}
