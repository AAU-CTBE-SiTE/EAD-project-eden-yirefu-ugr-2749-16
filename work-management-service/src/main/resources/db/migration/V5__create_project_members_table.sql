CREATE TABLE project_members (
    id          UUID                     PRIMARY KEY,
    project_id  UUID                     NOT NULL,
    employee_id UUID                     NOT NULL,
    added_by    UUID                     NOT NULL,
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_pm_project FOREIGN KEY (project_id) REFERENCES projects (id),
    CONSTRAINT fk_pm_employee FOREIGN KEY (employee_id) REFERENCES employees (id),
    CONSTRAINT uk_project_members_project_employee UNIQUE (project_id, employee_id)
);

CREATE INDEX idx_pm_project_id ON project_members (project_id);
CREATE INDEX idx_pm_employee_id ON project_members (employee_id);
