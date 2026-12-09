package db.migration;

import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Locale;

/**
 * Aligns legacy PostgreSQL Hibernate OID columns with V3's BYTEA schema.
 * Large objects are deliberately left in place after their contents are copied.
 */
public class V4__relatorio_pdf_bytea extends BaseJavaMigration {
    @Override
    public void migrate(Context context) throws Exception {
        Connection connection = context.getConnection();
        if (!"PostgreSQL".equalsIgnoreCase(connection.getMetaData().getDatabaseProductName())) {
            return;
        }

        String columnType = findColumnType(connection);
        if ("bytea".equals(columnType)) {
            return;
        }
        if (!"oid".equals(columnType)) {
            throw new SQLException("Tipo inesperado para relatorios.conteudo_pdf; migração cancelada.");
        }

        try (Statement statement = connection.createStatement()) {
            statement.execute("ALTER TABLE relatorios ALTER COLUMN conteudo_pdf TYPE BYTEA "
                    + "USING lo_get(conteudo_pdf)");
        }
    }

    private String findColumnType(Connection connection) throws SQLException {
        String sql = "SELECT lower(udt_name) FROM information_schema.columns "
                + "WHERE table_schema = current_schema() AND table_name = ? AND column_name = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, "relatorios");
            statement.setString(2, "conteudo_pdf");
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    throw new SQLException("Coluna relatorios.conteudo_pdf não encontrada; migração cancelada.");
                }
                return result.getString(1).toLowerCase(Locale.ROOT);
            }
        }
    }
}
