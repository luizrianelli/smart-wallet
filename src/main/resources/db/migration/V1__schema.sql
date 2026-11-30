CREATE TABLE usuarios (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
 nome VARCHAR(100) NOT NULL,
 email VARCHAR(254) NOT NULL UNIQUE,
 senha_hash VARCHAR(100) NOT NULL
);
CREATE TABLE transacoes (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
 usuario_id BIGINT NOT NULL,
 valor DECIMAL(15,2) NOT NULL,
 data DATE NOT NULL,
 descricao VARCHAR(250) NOT NULL,
 categoria VARCHAR(60) NOT NULL,
 CONSTRAINT fk_transacao_usuario FOREIGN KEY (usuario_id) REFERENCES usuarios(id),
 CONSTRAINT ck_transacao_valor CHECK (valor > 0)
);
CREATE INDEX idx_transacoes_usuario_data ON transacoes(usuario_id,data);
CREATE TABLE metas_financeiras (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
 usuario_id BIGINT NOT NULL,
 titulo VARCHAR(100) NOT NULL,
 valor_alvo DECIMAL(15,2) NOT NULL,
 valor_atual DECIMAL(15,2) NOT NULL,
 prazo DATE NOT NULL,
 CONSTRAINT fk_meta_usuario FOREIGN KEY (usuario_id) REFERENCES usuarios(id),
 CONSTRAINT ck_meta_valor CHECK (valor_alvo > 0 AND valor_atual >= 0)
);
CREATE INDEX idx_metas_usuario ON metas_financeiras(usuario_id);
CREATE TABLE analises_financeiras (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
 usuario_id BIGINT NOT NULL,
 mes VARCHAR(7) NOT NULL,
 fingerprint VARCHAR(64) NOT NULL,
 conselho LONGTEXT NOT NULL,
 criada_em TIMESTAMP(6) NOT NULL,
 CONSTRAINT fk_analise_usuario FOREIGN KEY (usuario_id) REFERENCES usuarios(id)
);
CREATE INDEX idx_analises_usuario_mes_hash ON analises_financeiras(usuario_id,mes,fingerprint);
