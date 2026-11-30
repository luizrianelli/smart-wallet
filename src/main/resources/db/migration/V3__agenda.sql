CREATE TABLE despesas_agendadas (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
 usuario_id BIGINT NOT NULL,
 descricao VARCHAR(250) NOT NULL,
 categoria VARCHAR(60) NOT NULL,
 tipo VARCHAR(20) NOT NULL,
 valor DECIMAL(15,2) NOT NULL,
 juros DECIMAL(15,2) NOT NULL,
 primeiro_vencimento DATE NOT NULL,
 parcelas INT NOT NULL,
 encerrada_em DATE,
 CONSTRAINT fk_agenda_usuario FOREIGN KEY (usuario_id) REFERENCES usuarios(id)
);
CREATE INDEX idx_agenda_usuario ON despesas_agendadas(usuario_id);
CREATE TABLE pagamentos_agendados (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
 agenda_id BIGINT NOT NULL,
 vencimento DATE NOT NULL,
 transacao_id BIGINT NOT NULL UNIQUE,
 CONSTRAINT uq_pagamento_agenda UNIQUE (agenda_id,vencimento),
 CONSTRAINT fk_pagamento_agenda FOREIGN KEY (agenda_id) REFERENCES despesas_agendadas(id),
 CONSTRAINT fk_pagamento_transacao FOREIGN KEY (transacao_id) REFERENCES transacoes(id) ON DELETE CASCADE
);
