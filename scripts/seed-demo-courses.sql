\set ON_ERROR_STOP on
BEGIN;
SELECT pg_advisory_xact_lock(1263424597, 1);

WITH demo(id, name, teacher_id, capacity, location, day_of_week, start_period, end_period,
          category, major_id, grade, nature, general_type) AS (
    VALUES
        ('c1', '数据结构', 'u2', 60, 'A101', 1, 1, 2, 'MAJOR', 'major1', 0, 'REQUIRED', NULL),
        ('c2', '操作系统', 'u2', 50, 'B204', 2, 3, 4, 'MAJOR', 'major2', 0, 'REQUIRED', NULL),
        ('c3', '数据库原理', 'u2', 45, 'A206', 4, 1, 2, 'MAJOR', 'major1', 2023, 'ELECTIVE_REQUIRED', NULL),
        ('c4', '高级英语写作', 'u3', 40, 'E205', 4, 5, 6, 'MAJOR', 'major3', 2024, 'REQUIRED', NULL),
        ('c5', '计算机网络', 'u2', 80, 'C302', 3, 5, 6, 'GENERAL', NULL, 2024, '', '科学精神'),
        ('c6', '软件工程', 'u2', 70, 'D105', 5, 7, 8, 'GENERAL', NULL, 0, '', '科学精神'),
        ('c7', '大学英语', 'u3', 120, 'E301', 1, 3, 4, 'GENERAL', NULL, 0, '', '人文经典'),
        ('c8', '体育（篮球）', 'u3', 30, '操场', 3, 9, 10, 'GENERAL', NULL, 0, '', '艺术鉴赏'),
        ('c9', '中国近现代史纲要', 'u2', 100, 'G101', 5, 1, 2, 'GENERAL', NULL, 0, '', '四史教育')
), inserted AS (
    INSERT INTO xuanke_servlet.courses (id, name, teacher_id, capacity, location, day_of_week,
        start_period, end_period, status, category, major_id, grade, nature)
    SELECT id, name, teacher_id, capacity, location, day_of_week, start_period, end_period,
        'OPEN', category, major_id, grade, nature
    FROM demo
    ON CONFLICT (id) DO NOTHING
    RETURNING id
)
INSERT INTO xuanke_servlet.course_field_values (course_id, field_id, value)
SELECT inserted.id, 'f1', demo.general_type
FROM inserted JOIN demo USING (id)
WHERE demo.general_type IS NOT NULL;

COMMIT;
