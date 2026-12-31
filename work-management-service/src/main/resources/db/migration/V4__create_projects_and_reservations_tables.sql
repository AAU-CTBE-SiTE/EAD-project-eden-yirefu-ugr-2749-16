CREATE TABLE projects (
    id           UUID                     PRIMARY KEY,
    name         VARCHAR(150)             NOT NULL,
    description  VARCHAR(2000),
    client_id    UUID                     NOT NULL,
    manager_id   UUID                     NOT NULL,
    status       VARCHAR(20)              NOT NULL,
    start_date   DATE                     NOT NULL,
    end_date     DATE                     NOT NULL,
    budget       NUMERIC(15, 2)           NOT NULL,
    created_by   UUID                     NOT NULL,
    completed_at TIMESTAMP WITH TIME ZONE,
    created_at   TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at   TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_projects_client FOREIGN KEY (client_id) REFERENCES clients (id),
    CONSTRAINT chk_projects_status CHECK (status IN ('ACTIVE', 'COMPLETED')),
    CONSTRAINT chk_projects_dates CHECK (end_date >= start_date),
    CONSTRAINT chk_projects_budget CHECK (budget >= 0)
);

CREATE INDEX idx_projects_client_id ON projects (client_id);
CREATE INDEX idx_projects_manager_id ON projects (manager_id);
CREATE INDEX idx_projects_status ON projects (status);

CREATE TABLE manager_change_reservations (
    request_id UUID                     PRIMARY KEY,
    manager_id UUID                     NOT NULL,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_mgr_reservations_manager ON manager_change_reservations (manager_id);
CREATE INDEX idx_mgr_reservations_expires ON manager_change_reservations (expires_at);
