-- Assignments should be scoped to a class to avoid leaking across classes.
ALTER TABLE assignment
    ADD COLUMN IF NOT EXISTS class_room_id BIGINT;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM pg_constraint
        WHERE conname = 'fk_assignment_class_room'
    ) THEN
        ALTER TABLE assignment
            ADD CONSTRAINT fk_assignment_class_room
                FOREIGN KEY (class_room_id) REFERENCES classes(id)
                ON DELETE CASCADE;
    END IF;
END $$;
