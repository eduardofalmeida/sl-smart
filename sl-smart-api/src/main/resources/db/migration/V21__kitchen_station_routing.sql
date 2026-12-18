-- Fase 12.3 (D-122): roteamento de itens por estação do KDS.
-- Estações são por loja; categoria e produto são da empresa. Por isso guardam o CÓDIGO da estação
-- (único e imutável por loja), resolvido no envio: produto > categoria > categoria pai > estação padrão.
ALTER TABLE category ADD COLUMN kitchen_station_code varchar(20);
ALTER TABLE product ADD COLUMN kitchen_station_code varchar(20);
ALTER TABLE category ADD CONSTRAINT ck_category_station_code
    CHECK (kitchen_station_code IS NULL OR kitchen_station_code = upper(btrim(kitchen_station_code)));
ALTER TABLE product ADD CONSTRAINT ck_product_station_code
    CHECK (kitchen_station_code IS NULL OR kitchen_station_code = upper(btrim(kitchen_station_code)));
