CREATE TABLE IF NOT EXISTS configuracoes_sistema (
    id BIGINT PRIMARY KEY,
    nome_comercio VARCHAR(120) NOT NULL,
    documento VARCHAR(32),
    email_contato VARCHAR(255),
    telefone VARCHAR(40),
    estoque_baixo_padrao INTEGER NOT NULL,
    dias_alerta_validade INTEGER NOT NULL
);

INSERT INTO configuracoes_sistema (
    id, nome_comercio, estoque_baixo_padrao, dias_alerta_validade
)
SELECT 1, 'Estoque Master', 5, 30
WHERE NOT EXISTS (SELECT 1 FROM configuracoes_sistema WHERE id = 1);
