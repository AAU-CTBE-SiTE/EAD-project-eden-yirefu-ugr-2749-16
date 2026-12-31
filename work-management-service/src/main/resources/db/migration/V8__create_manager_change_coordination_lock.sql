CREATE TABLE manager_change_coordination_lock (
    id SMALLINT PRIMARY KEY,
    CONSTRAINT chk_manager_change_coordination_lock_singleton CHECK (id = 1)
);

INSERT INTO manager_change_coordination_lock (id) VALUES (1);
