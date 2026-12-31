CREATE TABLE manager_change_requests (
    id                UUID                     PRIMARY KEY,
    manager_id        UUID                     NOT NULL,
    requested_by      UUID,
    change_type       VARCHAR(32)              NOT NULL,
    status            VARCHAR(32)              NOT NULL,
    blocking_projects VARCHAR(1000),
    reason            VARCHAR(255),
    trace_id          VARCHAR(64)              NOT NULL,
    created_at        TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at        TIMESTAMP WITH TIME ZONE NOT NULL,
    completed_at      TIMESTAMP WITH TIME ZONE,
    CONSTRAINT chk_mgr_change_type CHECK (change_type IN ('DEACTIVATE', 'PROMOTE_TO_ADMIN')),
    CONSTRAINT chk_mgr_change_status CHECK (status IN ('PENDING', 'COMPLETED', 'CANCELLED'))
);

CREATE INDEX idx_mgr_change_manager_id ON manager_change_requests (manager_id);
CREATE INDEX idx_mgr_change_status ON manager_change_requests (status);
