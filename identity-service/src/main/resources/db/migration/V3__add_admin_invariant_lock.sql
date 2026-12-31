CREATE TABLE admin_invariant_lock (
    id SMALLINT PRIMARY KEY,
    CONSTRAINT chk_admin_invariant_lock_id CHECK (id = 1)
);

INSERT INTO admin_invariant_lock (id) VALUES (1);
