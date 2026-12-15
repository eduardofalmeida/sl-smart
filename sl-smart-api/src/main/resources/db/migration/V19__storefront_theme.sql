-- Tema da vitrine pública (cardápio e acompanhamento). Não altera o tema do painel.
ALTER TABLE store_settings
    ADD COLUMN storefront_theme varchar(8) NOT NULL DEFAULT 'LIGHT';

ALTER TABLE store_settings
    ADD CONSTRAINT ck_store_settings_theme CHECK (storefront_theme IN ('LIGHT', 'DARK'));
