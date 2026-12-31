CREATE TABLE audit_records (
    id          UUID                     PRIMARY KEY,
    actor_id    UUID,
    action      VARCHAR(64)              NOT NULL,
    entity_type VARCHAR(64)              NOT NULL,
    entity_id   UUID                     NOT NULL,
    trace_id    VARCHAR(64)              NOT NULL,
    details     VARCHAR(500),
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_wm_audit_entity ON audit_records (entity_type, entity_id);
CREATE INDEX idx_wm_audit_actor ON audit_records (actor_id);
CREATE INDEX idx_wm_audit_created_at ON audit_records (created_at);
