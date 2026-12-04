BEGIN;

CREATE SCHEMA IF NOT EXISTS course_lab;
CREATE TABLE IF NOT EXISTS course_lab.students (
    student_id text COLLATE "C" PRIMARY KEY,
    student_name text NOT NULL,
    password text NOT NULL
);
CREATE TABLE IF NOT EXISTS course_lab.courses (
    course_id text COLLATE "C" PRIMARY KEY,
    course_name text NOT NULL,
    teacher_name text NOT NULL,
    credits integer NOT NULL CHECK (credits >= 0),
    capacity integer NOT NULL CHECK (capacity >= 0),
    remaining integer NOT NULL CHECK (remaining BETWEEN 0 AND capacity)
);

INSERT INTO course_lab.students (student_id, student_name, password) VALUES
    ('20260001', '张三', 'demo123'),
    ('20260002', '李四', 'demo456')
ON CONFLICT (student_id) DO UPDATE SET
    student_name = EXCLUDED.student_name, password = EXCLUDED.password;

INSERT INTO course_lab.courses (course_id, course_name, teacher_name, credits, capacity, remaining) VALUES
    ('CS001', 'Web应用开发', '王老师', 3, 40, 15),
    ('CS002', '计算机网络', '李老师', 4, 50, 8),
    ('CS003', '数据库原理', '张老师', 3, 40, 0),
    ('CS004', '操作系统', '刘老师', 4, 60, 20)
ON CONFLICT (course_id) DO UPDATE SET
    course_name = EXCLUDED.course_name, teacher_name = EXCLUDED.teacher_name,
    credits = EXCLUDED.credits, capacity = EXCLUDED.capacity, remaining = EXCLUDED.remaining;

COMMIT;
