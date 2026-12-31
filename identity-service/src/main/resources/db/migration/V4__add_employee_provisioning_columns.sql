ALTER TABLE users ADD COLUMN provisioning_request_id UUID;
ALTER TABLE users ADD COLUMN provisioning_state VARCHAR(20) NOT NULL DEFAULT 'READY';
ALTER TABLE users ADD CONSTRAINT uk_users_provisioning_request_id UNIQUE (provisioning_request_id);
ALTER TABLE users ADD CONSTRAINT chk_users_provisioning_state CHECK (provisioning_state IN ('READY', 'PENDING_PROFILE'));
