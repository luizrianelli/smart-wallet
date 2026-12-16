-- Integração com o bot do Telegram
ALTER TABLE usuarios ADD COLUMN telegram_chat_id BIGINT NULL;
ALTER TABLE usuarios ADD COLUMN telegram_codigo VARCHAR(16) NULL;
ALTER TABLE usuarios ADD COLUMN telegram_codigo_expira TIMESTAMP(6) NULL;
CREATE UNIQUE INDEX uq_usuarios_telegram_chat ON usuarios (telegram_chat_id);
CREATE UNIQUE INDEX uq_usuarios_telegram_codigo ON usuarios (telegram_codigo);
