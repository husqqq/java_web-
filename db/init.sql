BEGIN;
CREATE EXTENSION IF NOT EXISTS pgcrypto WITH SCHEMA public;
CREATE SCHEMA IF NOT EXISTS xuanke_servlet;
SET LOCAL search_path TO xuanke_servlet, pg_catalog;

CREATE TABLE IF NOT EXISTS app_init (version integer PRIMARY KEY);
CREATE SEQUENCE IF NOT EXISTS app_id_seq START WITH 101;
CREATE TABLE IF NOT EXISTS colleges (id text PRIMARY KEY, name text NOT NULL UNIQUE);
CREATE TABLE IF NOT EXISTS majors (
    id text PRIMARY KEY, college_id text NOT NULL REFERENCES colleges, name text NOT NULL,
    UNIQUE (college_id,name)
);
CREATE TABLE IF NOT EXISTS users (
    id text PRIMARY KEY, username text NOT NULL UNIQUE, password_hash text NOT NULL, name text NOT NULL,
    role text NOT NULL CHECK (role IN ('ADMIN','TEACHER','STUDENT')),
    college_id text REFERENCES colleges, major_id text REFERENCES majors, grade integer NOT NULL
);
CREATE TABLE IF NOT EXISTS login_sessions (
    token_hash text PRIMARY KEY, user_id text REFERENCES users ON DELETE CASCADE,
    expires_at timestamptz NOT NULL, revoked boolean NOT NULL DEFAULT false
);
CREATE UNIQUE INDEX IF NOT EXISTS login_sessions_one_active
    ON login_sessions (user_id) WHERE NOT revoked;
CREATE INDEX IF NOT EXISTS login_sessions_expiry ON login_sessions (expires_at);
CREATE TABLE IF NOT EXISTS login_captchas (
    browser_hash text PRIMARY KEY, id text NOT NULL, answer text NOT NULL, expires_at timestamptz NOT NULL
);
CREATE INDEX IF NOT EXISTS login_captchas_expiry ON login_captchas (expires_at);
CREATE TABLE IF NOT EXISTS courses (
    id text PRIMARY KEY, name text NOT NULL, teacher_id text REFERENCES users,
    capacity integer NOT NULL CHECK (capacity BETWEEN 1 AND 5000), location text NOT NULL,
    status text NOT NULL CHECK (status IN ('OPEN','CLOSED')),
    category text NOT NULL CHECK (category IN ('GENERAL','MAJOR')),
    major_id text REFERENCES majors, grade integer NOT NULL, nature text NOT NULL,
    day_of_week integer NOT NULL, start_period integer NOT NULL, end_period integer NOT NULL,
    CHECK ((day_of_week=0 AND start_period=0 AND end_period=0)
        OR (day_of_week BETWEEN 1 AND 7 AND start_period BETWEEN 1 AND 12 AND end_period BETWEEN start_period AND 12)),
    CHECK ((category='GENERAL' AND major_id IS NULL AND nature='')
        OR (category='MAJOR' AND major_id IS NOT NULL AND nature IN ('REQUIRED','ELECTIVE_REQUIRED')))
);
CREATE TABLE IF NOT EXISTS course_fields (
    id text PRIMARY KEY, name text NOT NULL UNIQUE, type text NOT NULL CHECK (type IN ('SELECT','TEXT')),
    required boolean NOT NULL, options text[] NOT NULL
);
CREATE TABLE IF NOT EXISTS course_field_values (
    course_id text NOT NULL REFERENCES courses ON DELETE CASCADE,
    field_id text NOT NULL REFERENCES course_fields, value text NOT NULL,
    PRIMARY KEY (course_id,field_id)
);
CREATE TABLE IF NOT EXISTS enrollments (
    id bigint PRIMARY KEY, user_id text NOT NULL REFERENCES users, course_id text REFERENCES courses ON DELETE SET NULL,
    status text NOT NULL CHECK (status IN ('CONFIRMED','WAITING','DROPPED','FAILED')),
    message text NOT NULL, created_at timestamp NOT NULL, snapshot jsonb NOT NULL,
    CHECK (course_id IS NOT NULL OR status IN ('DROPPED','FAILED'))
);
CREATE UNIQUE INDEX IF NOT EXISTS enrollments_one_active
    ON enrollments (user_id,course_id) WHERE status IN ('CONFIRMED','WAITING');
CREATE INDEX IF NOT EXISTS enrollments_course_status ON enrollments (course_id,status,id);
CREATE INDEX IF NOT EXISTS enrollments_user_history ON enrollments (user_id,id DESC);

ALTER TABLE courses ADD COLUMN IF NOT EXISTS credits integer CHECK (credits >= 0);
ALTER TABLE courses ADD COLUMN IF NOT EXISTS reserved integer NOT NULL DEFAULT 0 CHECK (reserved BETWEEN 0 AND capacity);
INSERT INTO colleges VALUES ('college1','计算机学院'), ('college2','外国语学院') ON CONFLICT DO NOTHING;
INSERT INTO majors VALUES ('major1','college1','软件工程'),('major2','college1','计算机科学与技术'),('major3','college2','英语') ON CONFLICT DO NOTHING;
INSERT INTO course_fields VALUES ('f1','通识类型','SELECT',true,ARRAY['人文经典','四史教育','艺术鉴赏','科学精神']),
('f2','备注','TEXT',false,ARRAY[]::text[]) ON CONFLICT DO NOTHING;
INSERT INTO users (id,username,name,password_hash,role,major_id,grade) VALUES
('lab-s1','20260001','张三','plain:demo123','STUDENT','major1',2026),
('lab-s2','20260002','李四','plain:demo456','STUDENT','major1',2026) ON CONFLICT DO NOTHING;
INSERT INTO users (id,username,name,password_hash,role,college_id,grade)
SELECT id,id,name,'disabled','TEACHER','college1',0 FROM (VALUES
('lab-t1','王老师'),('lab-t2','李老师'),('lab-t3','张老师'),('lab-t4','刘老师')) t(id,name)
ON CONFLICT DO NOTHING;
INSERT INTO courses (id,name,teacher_id,credits,capacity,reserved,location,status,category,grade,nature,day_of_week,start_period,end_period)
SELECT id,name,teacher,credits,capacity,capacity-remaining,'','OPEN','GENERAL',0,'',0,0,0
FROM (VALUES ('CS001','Web应用开发','lab-t1',3,40,15),('CS002','计算机网络','lab-t2',4,50,8),
('CS003','数据库原理','lab-t3',3,40,0),('CS004','操作系统','lab-t4',4,60,20)) t(id,name,teacher,credits,capacity,remaining)
ON CONFLICT DO NOTHING;
INSERT INTO course_field_values SELECT id,'f1','科学精神' FROM courses WHERE id IN ('CS001','CS002','CS003','CS004') ON CONFLICT DO NOTHING;
COMMIT;
