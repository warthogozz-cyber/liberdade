-- Construtor (Plano 15, RF-03): optional module and family reactive boards.

CREATE TABLE builder_boards (
    id             uuid        PRIMARY KEY DEFAULT uuidv7(),
    workspace_id   uuid        NOT NULL REFERENCES workspaces (id) ON DELETE CASCADE,
    title          text        NOT NULL CHECK (char_length(btrim(title)) BETWEEN 1 AND 80),
    description    text        NULL     CHECK (description IS NULL OR char_length(btrim(description)) <= 240),
    template_slug  text        NULL     CHECK (template_slug IS NULL OR template_slug ~ '^[a-z0-9-]{1,64}$'),
    schema_version int         NOT NULL DEFAULT 1 CHECK (schema_version = 1),
    definition     jsonb       NOT NULL,
    archived_at    timestamptz NULL,
    version        int         NOT NULL DEFAULT 1 CHECK (version >= 1),
    created_by     uuid        NULL,
    created_at     timestamptz NOT NULL DEFAULT now(),
    updated_at     timestamptz NOT NULL DEFAULT now(),
    UNIQUE (workspace_id, id),
    FOREIGN KEY (workspace_id, created_by)
        REFERENCES memberships (workspace_id, id) ON DELETE SET NULL (created_by)
);

-- Active and archived family boards, newest updates first.
CREATE INDEX builder_boards_by_workspace
    ON builder_boards (workspace_id, archived_at, updated_at DESC, id);

-- Allows toggling the builder module on and off.
ALTER TABLE workspace_modules DROP CONSTRAINT workspace_modules_module_key_check;
ALTER TABLE workspace_modules ADD CONSTRAINT workspace_modules_module_key_check
    CHECK (module_key IN ('planning', 'indicators', 'gamification', 'ventures', 'markets', 'learn', 'builder'));

-- Allows auditing permanent board deletion (mirroring VENTURE).
ALTER TABLE audit_events DROP CONSTRAINT audit_events_target_type_check;
ALTER TABLE audit_events ADD CONSTRAINT audit_events_target_type_check
    CHECK (target_type IN ('USER', 'MEMBERSHIP', 'INVITATION', 'WORKSPACE', 'MODULE', 'CONSENT', 'ORDER', 'PLAN',
                           'RECURRING_RULE', 'GOAL', 'ACCOUNT', 'VENTURE', 'MARKET', 'RECEIPT', 'PRODUCT', 'BOARD'));
