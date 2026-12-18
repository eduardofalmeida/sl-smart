-- Fase 12.7 (D-126): estoque por composição.

-- Ficha técnica: a quantidade digitada pelo usuário e a unidade dela; quantity segue na unidade do insumo.
ALTER TABLE recipe_item ADD COLUMN input_unit varchar(3);
ALTER TABLE recipe_item ADD COLUMN input_quantity numeric(14,4);
ALTER TABLE recipe_item ADD CONSTRAINT ck_recipe_input CHECK (
    (input_unit IS NULL AND input_quantity IS NULL)
    OR (input_unit IN ('UN', 'CX', 'PCT', 'DZ', 'KG', 'G', 'L', 'ML') AND input_quantity > 0));

-- Embalagem de compra da variação: 1 unidade de compra = purchase_factor unidades de estoque.
ALTER TABLE product_variant ADD COLUMN purchase_unit varchar(3);
ALTER TABLE product_variant ADD COLUMN purchase_factor numeric(12,3);
ALTER TABLE product_variant ADD CONSTRAINT ck_variant_purchase CHECK (
    (purchase_unit IS NULL AND purchase_factor IS NULL)
    OR (purchase_unit IN ('UN', 'CX', 'PCT', 'DZ', 'KG', 'G', 'L', 'ML') AND purchase_factor > 0));

-- Pedido de compra: quantidade e custo do item ficam na unidade de compra; o fator converte para o estoque.
ALTER TABLE purchase_order_item ADD COLUMN purchase_unit varchar(3);
ALTER TABLE purchase_order_item ADD COLUMN purchase_factor numeric(12,3) NOT NULL DEFAULT 1;
ALTER TABLE purchase_order_item ADD CONSTRAINT ck_purchase_order_item_factor CHECK (purchase_factor > 0);

-- Insumo do adicional (bacon extra, dose extra).
ALTER TABLE product_addon ADD COLUMN ingredient_variant_id uuid;
ALTER TABLE product_addon ADD COLUMN ingredient_quantity numeric(14,4);
ALTER TABLE product_addon ADD CONSTRAINT fk_addon_ingredient FOREIGN KEY (ingredient_variant_id, tenant_id)
    REFERENCES product_variant (id, tenant_id);
ALTER TABLE product_addon ADD CONSTRAINT ck_addon_ingredient CHECK (
    (ingredient_variant_id IS NULL AND ingredient_quantity IS NULL)
    OR (ingredient_variant_id IS NOT NULL AND ingredient_quantity > 0));

-- Insumo insuficiente na venda: WARN (avisa e permite), BLOCK (recusa) ou IGNORE.
ALTER TABLE store ADD COLUMN stock_shortage_policy varchar(10) NOT NULL DEFAULT 'WARN';
ALTER TABLE store ADD CONSTRAINT ck_store_stock_shortage CHECK (stock_shortage_policy IN ('WARN', 'BLOCK', 'IGNORE'));

-- Venda com insumo insuficiente pode deixar o saldo negativo (WARN/IGNORE); a reserva continua não negativa.
ALTER TABLE stock_balance DROP CONSTRAINT ck_stock_balance_qty;
ALTER TABLE stock_balance ADD CONSTRAINT ck_stock_balance_qty CHECK (reserved_quantity >= 0);
