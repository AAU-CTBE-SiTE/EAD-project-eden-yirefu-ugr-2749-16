CREATE TABLE employees (
    id                      UUID                     PRIMARY KEY,
    user_id                 UUID,
    provisioning_request_id UUID                     NOT NULL,
    full_name               VARCHAR(120)             NOT NULL,
    email                   VARCHAR(255)             NOT NULL,
    position                VARCHAR(120)             NOT NULL,
    contact_phone           VARCHAR(40),
    contact_address         VARCHAR(255),
    active                  BOOLEAN                  NOT NULL DEFAULT FALSE,
    provisioning_status     VARCHAR(32)              NOT NULL,
    last_sync_error         VARCHAR(255),
    name_sync_pending       BOOLEAN                  NOT NULL DEFAULT FALSE,
    created_at              TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at              TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uk_employees_user_id UNIQUE (user_id),
    CONSTRAINT uk_employees_provisioning_request_id UNIQUE (provisioning_request_id),
    CONSTRAINT uk_employees_email UNIQUE (email),
    CONSTRAINT chk_employees_provisioning_status CHECK (
        provisioning_status IN (
            'IDENTITY_PENDING',
            'ACTIVATION_PENDING',
            'ACTIVE',
            'DEACTIVATION_SYNC_PENDING',
            'DEACTIVATED',
            'REACTIVATION_SYNC_PENDING'
        )
    )
);

CREATE INDEX idx_employees_active ON employees (active);
CREATE INDEX idx_employees_provisioning_status ON employees (provisioning_status);
CREATE INDEX idx_employees_full_name ON employees (full_name);
