-- Programa de pontos da empresa. O saldo continua no cliente; a regra passa a ser opcional.
ALTER TABLE tenant
    ADD COLUMN loyalty_enabled boolean NOT NULL DEFAULT false,
    ADD COLUMN loyalty_reais_per_point integer NOT NULL DEFAULT 1;

ALTER TABLE tenant
    ADD CONSTRAINT ck_tenant_loyalty_reais CHECK (loyalty_reais_per_point BETWEEN 1 AND 1000);
