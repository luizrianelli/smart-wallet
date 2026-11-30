ALTER TABLE despesas_agendadas ADD natureza VARCHAR(20) NOT NULL DEFAULT 'DESPESA';
ALTER TABLE pagamentos_agendados DROP FOREIGN KEY fk_pagamento_transacao;
ALTER TABLE pagamentos_agendados MODIFY COLUMN transacao_id BIGINT NULL;
ALTER TABLE pagamentos_agendados ADD CONSTRAINT fk_pagamento_transacao FOREIGN KEY (transacao_id) REFERENCES transacoes(id) ON DELETE CASCADE;
ALTER TABLE pagamentos_agendados ADD receita_id BIGINT;
ALTER TABLE pagamentos_agendados ADD CONSTRAINT uq_pagamento_receita UNIQUE (receita_id);
ALTER TABLE pagamentos_agendados ADD CONSTRAINT fk_pagamento_receita FOREIGN KEY (receita_id) REFERENCES receitas(id) ON DELETE CASCADE;
ALTER TABLE pagamentos_agendados ADD CONSTRAINT ck_pagamento_natureza CHECK ((transacao_id IS NOT NULL AND receita_id IS NULL) OR (transacao_id IS NULL AND receita_id IS NOT NULL));
