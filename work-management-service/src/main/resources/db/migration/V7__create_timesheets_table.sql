CREATE TABLE timesheets (
    id               UUID                     PRIMARY KEY,
    employee_id      UUID                     NOT NULL,
    project_id       UUID                     NOT NULL,
    task_id          UUID,
    work_date        DATE                     NOT NULL,
    hours            NUMERIC(4, 2)            NOT NULL,
    description      VARCHAR(1000)            NOT NULL,
    status           VARCHAR(20)              NOT NULL,
    reviewed_by      UUID,
    reviewed_at      TIMESTAMP WITH TIME ZONE,
    rejection_reason VARCHAR(1000),
    created_at       TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at       TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_ts_employee FOREIGN KEY (employee_id) REFERENCES employees (id),
    CONSTRAINT fk_ts_project FOREIGN KEY (project_id) REFERENCES projects (id),
    CONSTRAINT fk_ts_task FOREIGN KEY (task_id) REFERENCES tasks (id),
    CONSTRAINT chk_ts_status CHECK (status IN ('SUBMITTED', 'APPROVED', 'REJECTED')),
    CONSTRAINT chk_ts_hours CHECK (hours > 0 AND hours <= 24)
);

CREATE INDEX idx_ts_employee_id ON timesheets (employee_id);
CREATE INDEX idx_ts_project_id ON timesheets (project_id);
CREATE INDEX idx_ts_status ON timesheets (status);
CREATE INDEX idx_ts_work_date ON timesheets (work_date);
