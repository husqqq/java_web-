\set ON_ERROR_STOP on
\set VERBOSITY terse
BEGIN;
SELECT pg_advisory_xact_lock(1263424597, 1);
WITH marker AS (
    INSERT INTO xuanke_servlet.app_init (version) VALUES (2)
    ON CONFLICT DO NOTHING RETURNING version
)
SELECT EXISTS (SELECT FROM marker) AS run_migration \gset
\if :run_migration
LOCK TABLE public.colleges, public.majors, public.users, public.courses, public.course_fields,
    public.course_field_options, public.course_field_values, public.enrollments, public.enrollment_queue IN SHARE MODE;

CREATE TEMP TABLE college_map ON COMMIT DROP AS
SELECT legacy.id AS old_id, coalesce(current.id, legacy.id::text) AS new_id
FROM public.colleges legacy LEFT JOIN xuanke_servlet.colleges current USING (name);

INSERT INTO xuanke_servlet.colleges (id, name)
SELECT mapping.new_id, legacy.name FROM public.colleges legacy JOIN college_map mapping ON mapping.old_id = legacy.id
ON CONFLICT (id) DO UPDATE SET name = excluded.name;

CREATE TEMP TABLE major_map ON COMMIT DROP AS
SELECT legacy.id AS old_id, coalesce(current.id, legacy.id::text) AS new_id
FROM public.majors legacy JOIN college_map college ON college.old_id = legacy.college_id
LEFT JOIN xuanke_servlet.majors current ON current.college_id = college.new_id AND current.name = legacy.name;

INSERT INTO xuanke_servlet.majors (id, college_id, name)
SELECT mapping.new_id, college.new_id, legacy.name
FROM public.majors legacy JOIN major_map mapping ON mapping.old_id = legacy.id
JOIN college_map college ON college.old_id = legacy.college_id
ON CONFLICT (id) DO UPDATE SET college_id = excluded.college_id, name = excluded.name;

CREATE TEMP TABLE user_map ON COMMIT DROP AS
SELECT legacy.id AS old_id, coalesce(current.id, legacy.id::text) AS new_id
FROM public.users legacy LEFT JOIN xuanke_servlet.users current USING (username);

INSERT INTO xuanke_servlet.users (id, username, password_hash, name, role, college_id, major_id, grade)
SELECT mapping.new_id, legacy.username, legacy.password, coalesce(nullif(legacy.real_name, ''), legacy.username), legacy.role,
       college.new_id, major.new_id, coalesce(legacy.grade, 0)
FROM public.users legacy JOIN user_map mapping ON mapping.old_id = legacy.id
LEFT JOIN college_map college ON college.old_id = legacy.college_id
LEFT JOIN major_map major ON major.old_id = legacy.major_id
ON CONFLICT (id) DO UPDATE SET password_hash = excluded.password_hash, name = excluded.name,
    role = excluded.role, college_id = excluded.college_id, major_id = excluded.major_id, grade = excluded.grade;

CREATE TEMP TABLE field_map ON COMMIT DROP AS
SELECT legacy.id AS old_id, coalesce(current.id, legacy.id::text) AS new_id
FROM public.course_fields legacy LEFT JOIN xuanke_servlet.course_fields current USING (name);

INSERT INTO xuanke_servlet.course_fields (id, name, type, required, options)
SELECT mapping.new_id, legacy.name, legacy.field_type, legacy.required,
       ARRAY(SELECT option_value FROM public.course_field_options
             WHERE field_id = legacy.id ORDER BY sort_order, id)
FROM public.course_fields legacy JOIN field_map mapping ON mapping.old_id = legacy.id
ON CONFLICT (id) DO UPDATE SET type = excluded.type, required = excluded.required, options = excluded.options;

CREATE TEMP TABLE course_map ON COMMIT DROP AS
SELECT legacy.id AS old_id, coalesce(current.id, legacy.id::text) AS new_id
FROM public.courses legacy LEFT JOIN user_map teacher ON teacher.old_id = legacy.teacher_id
LEFT JOIN xuanke_servlet.courses current ON current.name = legacy.name
    AND current.teacher_id = teacher.new_id AND current.id ~ '^c[1-9]$';

ALTER TABLE xuanke_servlet.courses ALTER COLUMN teacher_id DROP NOT NULL;

INSERT INTO xuanke_servlet.courses (id, name, teacher_id, capacity, location, status, category,
    major_id, grade, nature, day_of_week, start_period, end_period)
SELECT mapping.new_id, legacy.name, teacher.new_id, legacy.capacity, coalesce(legacy.location, ''),
       legacy.status, legacy.category, major.new_id, coalesce(legacy.grade, 0), coalesce(legacy.nature, ''),
       coalesce(legacy.day_of_week, 0), coalesce(legacy.start_period, 0), coalesce(legacy.end_period, 0)
FROM public.courses legacy JOIN course_map mapping ON mapping.old_id = legacy.id
LEFT JOIN user_map teacher ON teacher.old_id = legacy.teacher_id
LEFT JOIN major_map major ON major.old_id = legacy.major_id
ON CONFLICT (id) DO UPDATE SET name = excluded.name, teacher_id = excluded.teacher_id,
    capacity = excluded.capacity, location = excluded.location, status = excluded.status, category = excluded.category,
    major_id = excluded.major_id, grade = excluded.grade, nature = excluded.nature,
    day_of_week = excluded.day_of_week, start_period = excluded.start_period, end_period = excluded.end_period;

DELETE FROM xuanke_servlet.course_field_values target
USING course_map course, field_map field
WHERE target.course_id = course.new_id AND target.field_id = field.new_id;

INSERT INTO xuanke_servlet.course_field_values (course_id, field_id, value)
SELECT course.new_id, field.new_id, legacy.field_value
FROM public.course_field_values legacy JOIN course_map course ON course.old_id = legacy.course_id
JOIN field_map field ON field.old_id = legacy.field_id;

DO $$
BEGIN
    IF EXISTS (SELECT FROM public.enrollment_queue
               WHERE status NOT IN ('DONE', 'WAITING', 'CANCELLED', 'FAILED')) THEN
        RAISE EXCEPTION '旧系统仍有处理中或未知状态的选课请求';
    END IF;
END
$$;

CREATE TEMP TABLE legacy_enrollment ON COMMIT DROP AS
SELECT legacy.id AS old_id, legacy.student_id, legacy.course_id, legacy.created_at,
       'CONFIRMED' AS status, '选课成功' AS message
FROM public.enrollments legacy
UNION ALL
SELECT queue.id, queue.student_id, queue.course_id, queue.created_at,
       CASE WHEN queue.status IN ('CANCELLED', 'DONE') THEN 'DROPPED' ELSE queue.status END,
       CASE queue.status
           WHEN 'DONE' THEN '旧系统已选记录已结束'
           WHEN 'CANCELLED' THEN '已取消选课或候补'
           WHEN 'WAITING' THEN '课程已满，已加入候补'
           WHEN 'FAILED' THEN coalesce(queue.fail_message, '旧系统选课失败')
       END
FROM public.enrollment_queue queue
WHERE queue.status <> 'DONE' OR NOT EXISTS (
    SELECT FROM public.enrollments confirmed
    WHERE confirmed.student_id = queue.student_id AND confirmed.course_id = queue.course_id
);

WITH base AS (
    SELECT greatest((SELECT last_value FROM xuanke_servlet.app_id_seq),
                    (SELECT max(id) FROM xuanke_servlet.enrollments)) AS id
), counts AS (
    SELECT mapping.new_id, count(*) FILTER (WHERE legacy.status = 'CONFIRMED') AS confirmed,
           count(*) FILTER (WHERE legacy.status = 'WAITING') AS waiting
    FROM course_map mapping LEFT JOIN legacy_enrollment legacy ON legacy.course_id = mapping.old_id
    GROUP BY mapping.new_id
), snapshots AS (
    SELECT mapping.old_id, jsonb_build_object(
        'id', course.id, 'name', course.name, 'teacherId', coalesce(teacher.id, ''),
        'teacherName', coalesce(teacher.name, '未分配教师'),
        'capacity', course.capacity, 'enrolledCount', counts.confirmed, 'waitingCount', counts.waiting,
        'location', course.location, 'status', course.status, 'category', course.category,
        'majorId', coalesce(course.major_id, ''), 'majorName', coalesce(major.name, ''),
        'grade', course.grade, 'nature', course.nature,
        'dayOfWeek', course.day_of_week, 'startPeriod', course.start_period, 'endPeriod', course.end_period,
        'schedule', CASE WHEN course.day_of_week = 0 THEN '时间待定'
                         ELSE format('周%s %s–%s节', substr('一二三四五六日', course.day_of_week, 1),
                                     course.start_period, course.end_period) END,
        'fields', coalesce((SELECT jsonb_agg(jsonb_build_object('fieldId', field.id, 'name', field.name, 'value', entry.value)
                                           ORDER BY field.id)
                            FROM xuanke_servlet.course_field_values entry
                            JOIN xuanke_servlet.course_fields field ON field.id = entry.field_id
                            WHERE entry.course_id = course.id), '[]'::jsonb)
    ) AS snapshot
    FROM course_map mapping JOIN xuanke_servlet.courses course ON course.id = mapping.new_id
    LEFT JOIN xuanke_servlet.users teacher ON teacher.id = course.teacher_id
    LEFT JOIN xuanke_servlet.majors major ON major.id = course.major_id
    JOIN counts ON counts.new_id = mapping.new_id
)
INSERT INTO xuanke_servlet.enrollments (id, user_id, course_id, status, message, created_at, snapshot)
SELECT base.id + row_number() OVER (ORDER BY legacy.created_at, legacy.old_id),
       account.new_id, course.new_id, legacy.status, legacy.message, legacy.created_at,
       coalesce(snapshots.snapshot, jsonb_build_object(
           'id', legacy.course_id::text, 'name', '已删除课程（旧 ID ' || legacy.course_id || '）', 'fields', '[]'::jsonb))
FROM legacy_enrollment legacy CROSS JOIN base
LEFT JOIN user_map account ON account.old_id = legacy.student_id
LEFT JOIN course_map course ON course.old_id = legacy.course_id
LEFT JOIN snapshots ON snapshots.old_id = legacy.course_id;

DO $$
DECLARE
    next_id bigint;
BEGIN
    SELECT greatest((SELECT last_value FROM xuanke_servlet.app_id_seq),
                    (SELECT max(id) FROM xuanke_servlet.enrollments)) + 1 INTO next_id;
    EXECUTE format('ALTER SEQUENCE xuanke_servlet.app_id_seq RESTART WITH %s', next_id);
END
$$;

SELECT status, count(*) FROM legacy_enrollment GROUP BY status ORDER BY status;
\if :{?preview}
ROLLBACK;
\else
COMMIT;
\endif
\else
ROLLBACK;
\echo Legacy data already migrated.
\endif
