-- Product sales on transactions (plan 12.3): link an INCOME row to a venture product and quantity.
-- Note: venture_products already carries UNIQUE (workspace_id, venture_id, id) from V44.
ALTER TABLE transactions
    ADD COLUMN venture_product_id uuid NULL,
    ADD COLUMN quantity integer NULL,
    ADD CONSTRAINT transactions_quantity_income
        CHECK (quantity IS NULL OR (kind = 'INCOME' AND quantity BETWEEN 1 AND 100000)),
    ADD CONSTRAINT transactions_venture_product_kind
        CHECK (venture_product_id IS NULL OR (venture_id IS NOT NULL AND kind = 'INCOME')),
    ADD CONSTRAINT transactions_venture_product_fkey
        FOREIGN KEY (workspace_id, venture_id, venture_product_id)
        REFERENCES venture_products (workspace_id, venture_id, id)
        ON DELETE SET NULL (venture_product_id);

CREATE INDEX transactions_by_venture_product
    ON transactions (workspace_id, venture_product_id)
    WHERE venture_product_id IS NOT NULL;

-- Deterministic cleanup before FK actions on venture delete (avoids PG 18 RI trigger ordering
-- leaving venture_id NULL while venture_product_id is still NOT NULL and tripping the CHECK).
CREATE FUNCTION clear_transaction_venture_product() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    UPDATE transactions
       SET venture_product_id = NULL
     WHERE workspace_id = OLD.workspace_id
       AND venture_id = OLD.id
       AND venture_product_id IS NOT NULL;
    RETURN OLD;
END;
$$;

CREATE TRIGGER ventures_clear_transaction_product
    BEFORE DELETE ON ventures
    FOR EACH ROW EXECUTE FUNCTION clear_transaction_venture_product();
