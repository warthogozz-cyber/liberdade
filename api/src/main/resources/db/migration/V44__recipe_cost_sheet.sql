-- Recipe cost sheet (plan 12.1): pricing fields on projects and products, supplies and recipe lines.
ALTER TABLE ventures
    ADD COLUMN hourly_rate           numeric(19,4) NOT NULL DEFAULT 0 CHECK (hourly_rate >= 0),
    ADD COLUMN card_fee_percent      numeric(4,1)  NOT NULL DEFAULT 0 CHECK (card_fee_percent BETWEEN 0 AND 20),
    ADD COLUMN target_margin_percent numeric(4,1)  NOT NULL DEFAULT 50 CHECK (target_margin_percent BETWEEN 0 AND 90);

ALTER TABLE venture_products
    ADD COLUMN cost_mode      text         NOT NULL DEFAULT 'MANUAL' CHECK (cost_mode IN ('MANUAL', 'RECIPE')),
    ADD COLUMN recipe_yield   integer      NULL CHECK (recipe_yield BETWEEN 1 AND 10000),
    ADD COLUMN loss_percent   numeric(4,1) NOT NULL DEFAULT 5 CHECK (loss_percent BETWEEN 0 AND 50),
    ADD COLUMN labour_minutes integer      NOT NULL DEFAULT 0 CHECK (labour_minutes BETWEEN 0 AND 10000),
    ADD UNIQUE (workspace_id, id),
    ADD UNIQUE (workspace_id, venture_id, id);

CREATE TABLE venture_supplies (
    id               uuid          PRIMARY KEY DEFAULT uuidv7(),
    workspace_id     uuid          NOT NULL REFERENCES workspaces (id) ON DELETE CASCADE,
    venture_id       uuid          NOT NULL,
    name             text          NOT NULL CHECK (char_length(name) BETWEEN 1 AND 40),
    kind             text          NOT NULL CHECK (kind IN ('INGREDIENT', 'PACKAGING', 'OTHER')),
    unit             text          NOT NULL CHECK (unit IN ('G', 'ML', 'UN')),
    package_quantity numeric(12,3) NOT NULL CHECK (package_quantity > 0),
    package_price    numeric(19,4) NOT NULL CHECK (package_price > 0),
    position         integer       NOT NULL,
    FOREIGN KEY (workspace_id, venture_id) REFERENCES ventures (workspace_id, id) ON DELETE CASCADE,
    UNIQUE (workspace_id, id),
    UNIQUE (workspace_id, venture_id, id)
);

CREATE UNIQUE INDEX venture_supplies_name_unique ON venture_supplies (venture_id, lower(name));
CREATE INDEX venture_supplies_by_venture ON venture_supplies (workspace_id, venture_id);

CREATE TABLE venture_recipe_lines (
    id           uuid          PRIMARY KEY DEFAULT uuidv7(),
    workspace_id uuid          NOT NULL REFERENCES workspaces (id) ON DELETE CASCADE,
    venture_id   uuid          NOT NULL,
    product_id   uuid          NOT NULL,
    supply_id    uuid          NOT NULL,
    quantity     numeric(12,3) NOT NULL CHECK (quantity > 0),
    per          text          NOT NULL CHECK (per IN ('BATCH', 'UNIT')),
    position     integer       NOT NULL,
    FOREIGN KEY (workspace_id, venture_id, product_id)
        REFERENCES venture_products (workspace_id, venture_id, id) ON DELETE CASCADE,
    FOREIGN KEY (workspace_id, venture_id, supply_id)
        REFERENCES venture_supplies (workspace_id, venture_id, id) ON DELETE RESTRICT
);

CREATE INDEX venture_recipe_lines_by_product ON venture_recipe_lines (workspace_id, product_id);
