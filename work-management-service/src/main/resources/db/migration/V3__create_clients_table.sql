CREATE TABLE clients (
    id              UUID                     PRIMARY KEY,
    name            VARCHAR(150)             NOT NULL,
    contact_name    VARCHAR(120),
    contact_email   VARCHAR(255),
    contact_phone   VARCHAR(40),
    contact_address VARCHAR(255),
    status          VARCHAR(20)              NOT NULL,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at      TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uk_clients_name UNIQUE (name),
    CONSTRAINT chk_clients_status CHECK (status IN ('ACTIVE', 'INACTIVE'))
);

CREATE INDEX idx_clients_status ON clients (status);
CREATE INDEX idx_clients_name ON clients (name);
