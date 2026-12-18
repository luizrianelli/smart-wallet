-- Lançamentos em outra moeda: valor e moeda digitados e cotação usada na conversão
ALTER TABLE transacoes ADD COLUMN moeda_original VARCHAR(3) NULL;
ALTER TABLE transacoes ADD COLUMN valor_original DECIMAL(15,2) NULL;
ALTER TABLE transacoes ADD COLUMN cotacao DECIMAL(19,8) NULL;
ALTER TABLE receitas ADD COLUMN moeda_original VARCHAR(3) NULL;
ALTER TABLE receitas ADD COLUMN valor_original DECIMAL(15,2) NULL;
ALTER TABLE receitas ADD COLUMN cotacao DECIMAL(19,8) NULL;
