-- Fase 0: extensões necessárias à fundação.
-- pgcrypto: gen_random_uuid() e funções de hash usadas por tabelas com UUID.
-- pg_trgm: índices trigram para buscas textuais (produtos, clientes).
-- unaccent: buscas insensíveis a acentuação em português.
CREATE EXTENSION IF NOT EXISTS pgcrypto;
CREATE EXTENSION IF NOT EXISTS pg_trgm;
CREATE EXTENSION IF NOT EXISTS unaccent;
