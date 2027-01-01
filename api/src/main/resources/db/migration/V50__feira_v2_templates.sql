-- Reusable shopping list templates ("Feira v2", plan 13.3).
-- V40-V43 belong to plan 10; V44-V46 are reserved for plan 12.

CREATE TABLE shopping_list_templates (
    id           uuid        PRIMARY KEY DEFAULT uuidv7(),
    workspace_id uuid        NOT NULL REFERENCES workspaces (id) ON DELETE CASCADE,
    name         text        NOT NULL CHECK (char_length(btrim(name)) BETWEEN 1 AND 60),
    created_by   uuid        NULL,
    created_at   timestamptz NOT NULL DEFAULT now(),
    updated_at   timestamptz NOT NULL DEFAULT now(),
    UNIQUE (workspace_id, id),
    FOREIGN KEY (workspace_id, created_by)
        REFERENCES memberships (workspace_id, id) ON DELETE SET NULL (created_by)
);

CREATE UNIQUE INDEX shopping_list_templates_name_once
    ON shopping_list_templates (workspace_id, lower(btrim(name)));

CREATE TABLE shopping_list_template_items (
    id           uuid          PRIMARY KEY DEFAULT uuidv7(),
    workspace_id uuid          NOT NULL REFERENCES workspaces (id) ON DELETE CASCADE,
    template_id  uuid          NOT NULL,
    product_id   uuid          NOT NULL,
    quantity     numeric(19,4) NOT NULL DEFAULT 1 CHECK (quantity > 0),
    position     int           NOT NULL,
    UNIQUE (workspace_id, template_id, product_id),
    FOREIGN KEY (workspace_id, template_id)
        REFERENCES shopping_list_templates (workspace_id, id) ON DELETE CASCADE,
    FOREIGN KEY (workspace_id, product_id)
        REFERENCES products (workspace_id, id) ON DELETE CASCADE
);

-- Supports the 12m workspace-wide basket inflation query cleanly.
CREATE INDEX price_records_by_workspace_date
    ON price_records (workspace_id, observed_on DESC);
