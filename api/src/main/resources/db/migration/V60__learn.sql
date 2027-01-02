-- Central "Aprender" (Plano 14): optional module and per-member lesson progress.
-- audit_events_target_type_check is intentionally unchanged (lesson toggles are not audited).

CREATE TABLE learning_lesson_progress (
    workspace_id  uuid        NOT NULL REFERENCES workspaces (id) ON DELETE CASCADE,
    membership_id uuid        NOT NULL,
    track_slug    text        NOT NULL CHECK (track_slug ~ '^[a-z0-9-]{1,64}$'),
    lesson_slug   text        NOT NULL CHECK (lesson_slug ~ '^[a-z0-9-]{1,64}$'),
    completed_at  timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (workspace_id, membership_id, track_slug, lesson_slug),
    FOREIGN KEY (workspace_id, membership_id)
        REFERENCES memberships (workspace_id, id) ON DELETE CASCADE
);

-- Supports export and cleanup by workspace/member.
CREATE INDEX learning_lesson_progress_by_workspace
    ON learning_lesson_progress (workspace_id, completed_at);

-- Allows toggling the learn module on and off.
ALTER TABLE workspace_modules DROP CONSTRAINT workspace_modules_module_key_check;
ALTER TABLE workspace_modules ADD CONSTRAINT workspace_modules_module_key_check
    CHECK (module_key IN ('planning', 'indicators', 'gamification', 'ventures', 'markets', 'learn'));
