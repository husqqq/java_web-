\set ON_ERROR_STOP on
BEGIN;
SELECT pg_advisory_xact_lock(1263424597, 1);
INSERT INTO xuanke_servlet.users (id, username, password_hash, name, role, college_id, major_id, grade)
SELECT id, username, 'eHVhbmtlLWRlbW8tb25seQ==:h8R9sTr5PcaTO1MdnadmukDTFca6MQJoqzOvBBrwXUA=',
       name, role, college_id, major_id, grade
FROM (VALUES
    ('u1','admin','管理员','ADMIN',NULL,NULL,0),
    ('u2','teacher','张伟','TEACHER','college1',NULL,0),
    ('u3','teacher2','李娜','TEACHER','college2',NULL,0),
    ('u4','student','演示学生','STUDENT',NULL,'major1',2024),
    ('u5','student2','英语学生','STUDENT',NULL,'major3',2024),
    ('u6','student3','老生','STUDENT',NULL,'major1',2023)
) AS demo(id, username, name, role, college_id, major_id, grade)
ON CONFLICT DO NOTHING;
COMMIT;
