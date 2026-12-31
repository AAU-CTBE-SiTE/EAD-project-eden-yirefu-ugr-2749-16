CREATE TABLE tasks (
    id                   UUID                     PRIMARY KEY,
    project_id           UUID                     NOT NULL,
    title                VARCHAR(160)             NOT NULL,
    description          VARCHAR(2000),
    deadline             DATE                     NOT NULL,
    assignee_employee_id UUID                     NOT NULL,
    status               VARCHAR(20)              NOT NULL,
    created_by           UUID                     NOT NULL,
    last_reviewed_by     UUID,
    last_reviewed_at     TIMESTAMP WITH TIME ZONE,
    review_feedback      VARCHAR(1000),
    created_at           TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at           TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_tasks_project FOREIGN KEY (project_id) REFERENCES projects (id),
    CONSTRAINT fk_tasks_assignee FOREIGN KEY (assignee_employee_id) REFERENCES employees (id),
    CONSTRAINT chk_tasks_status CHECK (status IN ('TODO', 'IN_PROGRESS', 'IN_REVIEW', 'COMPLETED'))
);

CREATE INDEX idx_tasks_project_id ON tasks (project_id);
CREATE INDEX idx_tasks_assignee ON tasks (assignee_employee_id);
CREATE INDEX idx_tasks_status ON tasks (status);
CREATE INDEX idx_tasks_deadline ON tasks (deadline);
