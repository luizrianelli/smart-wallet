-- Versão da sessão: ao trocar a senha ou sair de todos os aparelhos, os tokens antigos deixam de valer.
ALTER TABLE usuarios ADD COLUMN token_versao INT NOT NULL DEFAULT 0;
