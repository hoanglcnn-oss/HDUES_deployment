-- Create table for per-class per-subject teacher assignment (Option A)
CREATE TABLE IF NOT EXISTS class_subject_teacher (
    id BIGSERIAL PRIMARY KEY,
    class_id BIGINT NOT NULL,
    subject_id BIGINT NOT NULL,
    teacher_id BIGINT NULL,
    CONSTRAINT uk_class_subject_teacher UNIQUE (class_id, subject_id),
    CONSTRAINT fk_cst_class FOREIGN KEY (class_id) REFERENCES classes(id) ON DELETE CASCADE,
    CONSTRAINT fk_cst_subject FOREIGN KEY (subject_id) REFERENCES subjects(id) ON DELETE CASCADE,
    CONSTRAINT fk_cst_teacher FOREIGN KEY (teacher_id) REFERENCES users(id) ON DELETE SET NULL
);

-- Backfill assignments for existing class-subject links.
-- Keep current behavior by setting teacher_id = classes.teacher_id (homeroom teacher) as initial subject teacher.
INSERT INTO class_subject_teacher (class_id, subject_id, teacher_id)
SELECT cs.class_id, cs.subject_id, c.teacher_id
FROM class_subject cs
JOIN classes c ON c.id = cs.class_id
ON CONFLICT (class_id, subject_id) DO NOTHING;
