-- Interrupção manual do cardápio público (abre/fecha além do horário).
ALTER TABLE store_settings
    ADD COLUMN accepting_orders boolean NOT NULL DEFAULT true;
