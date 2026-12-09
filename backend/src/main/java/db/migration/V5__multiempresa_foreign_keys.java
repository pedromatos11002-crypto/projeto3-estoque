package db.migration;

import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

/** Adds tenant-aware foreign keys after a read-only integrity preflight. */
public class V5__multiempresa_foreign_keys extends BaseJavaMigration {
    private record IntegrityCheck(String relation, String sql) {}

    private static final List<IntegrityCheck> INTEGRITY_CHECKS = List.of(
            new IntegrityCheck("produtos.categoria_id", """
                    SELECT COUNT(*) FROM produtos p LEFT JOIN categorias c ON c.id = p.categoria_id
                    WHERE p.categoria_id IS NOT NULL AND (c.id IS NULL OR c.empresa_id <> p.empresa_id)
                    """),
            new IntegrityCheck("movimentacoes.produto_id", """
                    SELECT COUNT(*) FROM movimentacoes m LEFT JOIN produtos p ON p.id = m.produto_id
                    WHERE m.produto_id IS NOT NULL AND (p.id IS NULL OR p.empresa_id <> m.empresa_id)
                    """),
            new IntegrityCheck("movimentacoes.usuario_id", """
                    SELECT COUNT(*) FROM movimentacoes m LEFT JOIN usuarios u ON u.id = m.usuario_id
                    WHERE m.usuario_id IS NOT NULL AND (u.id IS NULL OR u.empresa_id <> m.empresa_id)
                    """),
            new IntegrityCheck("solicitacoes_produto.funcionario_id", """
                    SELECT COUNT(*) FROM solicitacoes_produto s LEFT JOIN usuarios u ON u.id = s.funcionario_id
                    WHERE s.funcionario_id IS NOT NULL AND (u.id IS NULL OR u.empresa_id <> s.empresa_id)
                    """),
            new IntegrityCheck("solicitacoes_produto.produto_id", """
                    SELECT COUNT(*) FROM solicitacoes_produto s LEFT JOIN produtos p ON p.id = s.produto_id
                    WHERE s.produto_id IS NOT NULL AND (p.id IS NULL OR p.empresa_id <> s.empresa_id)
                    """),
            new IntegrityCheck("solicitacoes_produto.administrador_id", """
                    SELECT COUNT(*) FROM solicitacoes_produto s LEFT JOIN usuarios u ON u.id = s.administrador_id
                    WHERE s.administrador_id IS NOT NULL AND (u.id IS NULL OR u.empresa_id <> s.empresa_id)
                    """),
            new IntegrityCheck("solicitacoes_produto.categoria_id_proposta", """
                    SELECT COUNT(*) FROM solicitacoes_produto s LEFT JOIN categorias c ON c.id = s.categoria_id_proposta
                    WHERE s.categoria_id_proposta IS NOT NULL AND (c.id IS NULL OR c.empresa_id <> s.empresa_id)
                    """),
            new IntegrityCheck("notificacoes.usuario_id", """
                    SELECT COUNT(*) FROM notificacoes n LEFT JOIN usuarios u ON u.id = n.usuario_id
                    WHERE n.usuario_id IS NOT NULL AND (u.id IS NULL OR u.empresa_id <> n.empresa_id)
                    """),
            new IntegrityCheck("auditoria_atividades.usuario_id", """
                    SELECT COUNT(*) FROM auditoria_atividades a LEFT JOIN usuarios u ON u.id = a.usuario_id
                    WHERE a.usuario_id IS NOT NULL AND (u.id IS NULL OR u.empresa_id <> a.empresa_id)
                    """)
    );

    private static final List<String> DDL = List.of(
            "ALTER TABLE solicitacoes_produto ALTER COLUMN produto_id DROP NOT NULL",
            "ALTER TABLE usuarios ADD CONSTRAINT uq_usuarios_empresa_id UNIQUE (empresa_id, id)",
            "ALTER TABLE categorias ADD CONSTRAINT uq_categorias_empresa_id UNIQUE (empresa_id, id)",
            "ALTER TABLE produtos ADD CONSTRAINT uq_produtos_empresa_id UNIQUE (empresa_id, id)",
            "ALTER TABLE produtos ADD CONSTRAINT fk_produtos_empresa_categoria "
                    + "FOREIGN KEY (empresa_id, categoria_id) REFERENCES categorias (empresa_id, id)",
            "ALTER TABLE movimentacoes ADD CONSTRAINT fk_movimentacoes_empresa_produto "
                    + "FOREIGN KEY (empresa_id, produto_id) REFERENCES produtos (empresa_id, id)",
            "ALTER TABLE movimentacoes ADD CONSTRAINT fk_movimentacoes_empresa_usuario "
                    + "FOREIGN KEY (empresa_id, usuario_id) REFERENCES usuarios (empresa_id, id)",
            "ALTER TABLE solicitacoes_produto ADD CONSTRAINT fk_solicitacoes_empresa_funcionario "
                    + "FOREIGN KEY (empresa_id, funcionario_id) REFERENCES usuarios (empresa_id, id)",
            "ALTER TABLE solicitacoes_produto ADD CONSTRAINT fk_solicitacoes_empresa_produto "
                    + "FOREIGN KEY (empresa_id, produto_id) REFERENCES produtos (empresa_id, id)",
            "ALTER TABLE solicitacoes_produto ADD CONSTRAINT fk_solicitacoes_empresa_administrador "
                    + "FOREIGN KEY (empresa_id, administrador_id) REFERENCES usuarios (empresa_id, id)",
            "ALTER TABLE solicitacoes_produto ADD CONSTRAINT fk_solicitacoes_empresa_categoria "
                    + "FOREIGN KEY (empresa_id, categoria_id_proposta) REFERENCES categorias (empresa_id, id)",
            "ALTER TABLE notificacoes ADD CONSTRAINT fk_notificacoes_empresa_usuario "
                    + "FOREIGN KEY (empresa_id, usuario_id) REFERENCES usuarios (empresa_id, id)",
            "ALTER TABLE auditoria_atividades ADD CONSTRAINT fk_auditoria_empresa_usuario "
                    + "FOREIGN KEY (empresa_id, usuario_id) REFERENCES usuarios (empresa_id, id)"
    );

    @Override
    public void migrate(Context context) throws Exception {
        Connection connection = context.getConnection();
        validarIntegridadeExistente(connection);
        try (Statement statement = connection.createStatement()) {
            for (String sql : DDL) {
                statement.execute(sql);
            }
        }
    }

    private void validarIntegridadeExistente(Connection connection) throws SQLException {
        for (IntegrityCheck check : INTEGRITY_CHECKS) {
            try (PreparedStatement statement = connection.prepareStatement(check.sql());
                 ResultSet result = statement.executeQuery()) {
                result.next();
                long inconsistencias = result.getLong(1);
                if (inconsistencias > 0) {
                    throw new SQLException("V5 cancelada: " + check.relation() + " contém "
                            + inconsistencias + " referência(s) órfã(s) ou entre empresas. "
                            + "Revise os dados manualmente antes de tentar novamente.");
                }
            }
        }
    }
}
