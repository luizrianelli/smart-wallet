-- Moeda da conta (BRL, EUR ou USD)
ALTER TABLE usuarios ADD COLUMN moeda VARCHAR(3) NOT NULL DEFAULT 'BRL';
