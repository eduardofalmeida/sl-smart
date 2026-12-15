-- Intenção de pagamento do cardápio público: troco e até 2 meios.
ALTER TABLE delivery_order
    ADD COLUMN change_for numeric(12, 2),
    ADD COLUMN payment_amount numeric(12, 2),
    ADD COLUMN payment_kind_2 varchar(20),
    ADD COLUMN payment_amount_2 numeric(12, 2);

ALTER TABLE delivery_order
    ADD CONSTRAINT ck_delivery_order_change_for CHECK (change_for IS NULL OR change_for >= 0),
    ADD CONSTRAINT ck_delivery_order_payment_amount CHECK (payment_amount IS NULL OR payment_amount > 0),
    ADD CONSTRAINT ck_delivery_order_payment_2 CHECK (
        (payment_kind_2 IS NULL AND payment_amount_2 IS NULL)
        OR (
            payment_kind_2 IN ('CASH', 'PIX', 'DEBIT', 'CREDIT', 'MEAL_VOUCHER', 'STORE_CREDIT')
            AND payment_amount_2 IS NOT NULL
            AND payment_amount_2 > 0
            AND payment_amount IS NOT NULL
        )
    );
