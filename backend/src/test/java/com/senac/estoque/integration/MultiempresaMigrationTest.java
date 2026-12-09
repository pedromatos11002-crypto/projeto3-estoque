package com.senac.estoque.integration;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import java.sql.DriverManager;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MultiempresaMigrationTest {
    @Test
    void freshDatabaseAppliesAllVersionedMigrations() {
        String url = "jdbc:h2:mem:migracao-completa-" + UUID.randomUUID()
                + ";DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE";
        Flyway flyway = Flyway.configure().dataSource(url, "sa", "").load();

        var result = flyway.migrate();

        assertEquals(4, result.migrationsExecuted);
        assertEquals("4", flyway.info().current().getVersion().getVersion());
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
}
