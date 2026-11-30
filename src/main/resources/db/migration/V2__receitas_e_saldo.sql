ALTER TABLE usuarios ADD COLUMN saldo_inicial DECIMAL(15,2) NOT NULL DEFAULT 0;
CREATE TABLE receitas (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
 usuario_id BIGINT NOT NULL,
 valor DECIMAL(15,2) NOT NULL,
 data DATE NOT NULL,
 descricao VARCHAR(250) NOT NULL,
 categoria VARCHAR(60) NOT NULL,
 CONSTRAINT fk_receita_usuario FOREIGN KEY (usuario_id) REFERENCES usuarios(id),
 CONSTRAINT ck_receita_valor CHECK (valor > 0)
);
CREATE INDEX idx_receitas_usuario_data ON receitas(usuario_id,data);
