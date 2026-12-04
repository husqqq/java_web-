package edu.course.dao;

import edu.course.dao.Database.Jdbc;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.*;
import java.util.stream.Collectors;

public final class AcademicDao {
    public static Map<String,Object> map(Object... values) {
        Map<String,Object> result = new LinkedHashMap<>();
        for (int i=0; i<values.length; i+=2) result.put((String)values[i],values[i+1]);
        return result;
    }
    static String json(Object obj) {
        if (obj == null) return "null";
        if (obj instanceof DatabaseJson value) return value.text();
        if (obj instanceof Number || obj instanceof Boolean) return obj.toString();
        if (obj instanceof Map<?,?> m) return m.entrySet().stream()
            .map(e -> json(e.getKey().toString())+":"+json(e.getValue())).collect(Collectors.joining(",","{","}"));
        if (obj instanceof Collection<?> c) return c.stream().map(AcademicDao::json).collect(Collectors.joining(",","[","]"));
        StringBuilder s = new StringBuilder("\"");
        for (char c : obj.toString().toCharArray()) {
            switch(c) {
                case '"' -> s.append("\\\""); case '\\' -> s.append("\\\\");
                case '\n' -> s.append("\\n"); case '\r' -> s.append("\\r"); case '\t' -> s.append("\\t");
                default -> { if(c < 32) s.append(String.format("\\u%04x",(int)c)); else s.append(c); }
            }
        }
        return s.append('"').toString();
    }
    public static final class User {
        public String id, username, passwordHash, name, role, collegeId = "", majorId = "", majorName = "";
        public int grade;
        public Map<String,Object> view() { Map<String,Object> result=map("id",id,"username",username,"realName",name,"role",role,"collegeId",collegeId,"majorId",majorId,"majorName",majorName,"grade",grade); if(role.equals("GUEST")) result.put("guest",true); return result; }
    }
    public record College(String id, String name) {}
    public record DatabaseJson(String text) {}
    public static class Major {
        public String id,collegeId,name;
        public Major(String id,String college,String name) { this.id=id; this.collegeId=college; this.name=name; }
        public Map<String,Object> view(){return map("id",id,"collegeId",collegeId,"name",name);}
    }
    public static class Field {
        public String id,name,type; public boolean required; public List<String> options=List.of();
        public Map<String,Object> view(){return map("id",id,"name",name,"fieldType",type,"required",required,"options",options);}
    }
    public static class Course {
        public String id,name,teacherId,location,status="OPEN",category="GENERAL",majorId="",nature="";
        public String teacherName,majorName;
        public int credits,reserved,capacity,grade,day,start,end;
        public Map<String,String> fields=new LinkedHashMap<>();
        public Map<String,Object> view(Store s) {
            return map("id",id,"name",name,"teacherId",teacherId,"teacherName",teacherName,"capacity",capacity,"credits",credits,
                "enrolledCount",reserved+s.enrollments.count(id,"CONFIRMED"),"waitingCount",s.enrollments.count(id,"WAITING"),"location",location,"status",status,
                "category",category,"majorId",majorId,"majorName",majorName,"grade",grade,"nature",nature,
                "dayOfWeek",day,"startPeriod",start,"endPeriod",end,"schedule",schedule(),
                "fields",s.courses.fieldViews(id));
        }
        public String schedule() { return day==0?"时间待定":"周"+"一二三四五六日".charAt(day-1)+" "+start+"–"+end+"节"; }
    }
    public static class Enrollment {
        public String id,userId,courseId,status,message=""; public String createdAt=java.time.LocalDateTime.now().withNano(0).toString();
    }
    public static class Store {
        public final UserDao users=new UserDao();
        public final CourseRows courses=new CourseRows();
        public final CollegeDao colleges=new CollegeDao();
        public final MajorDao majors=new MajorDao();
        public final FieldDao fields=new FieldDao();
        public final EnrollmentDao enrollments=new EnrollmentDao();
        public String id(){return Jdbc.one("SELECT nextval('app_id_seq')::text", row->row.getString(1));}

    }
    public static class CollegeDao extends Jdbc {
        public College find(String id) {
            return one("SELECT id,name FROM colleges WHERE id=?",this::read,id);
        }
        public List<College> findAll() {
            return query("SELECT id,name FROM colleges"+ORDER_ID,this::read);
        }
        public boolean nameExists(String name,String exceptId) {
            return exists("SELECT 1 FROM colleges WHERE name=? AND id<>?",name,exceptId);
        }
        public void save(String id,String name) {
            execute("INSERT INTO colleges (id,name) VALUES (?,?) ON CONFLICT (id) DO UPDATE SET name=EXCLUDED.name",id,name);
        }
        public void delete(String id) { execute("DELETE FROM colleges WHERE id=?",id); }
        private College read(ResultSet row) throws SQLException {
            return new College(row.getString("id"),row.getString("name"));
        }
    }

    public static class MajorDao extends Jdbc {
        public Major find(String id) {
            return one("SELECT id,college_id,name FROM majors WHERE id=?",this::read,id);
        }
        public List<Major> findAll() {
            return query("SELECT id,college_id,name FROM majors"+ORDER_ID,this::read);
        }
        public boolean usesCollege(String id) {
            return exists("SELECT 1 FROM majors WHERE college_id=?",id);
        }
        public boolean nameExists(String collegeId,String name,String exceptId) {
            return exists("SELECT 1 FROM majors WHERE college_id=? AND name=? AND id<>?",collegeId,name,exceptId);
        }
        public void save(Major major) {
            execute("""
                INSERT INTO majors (id,college_id,name) VALUES (?,?,?)
                ON CONFLICT (id) DO UPDATE SET college_id=EXCLUDED.college_id,name=EXCLUDED.name
                """,major.id,major.collegeId,major.name);
        }
        public void delete(String id) { execute("DELETE FROM majors WHERE id=?",id); }
        private Major read(ResultSet row) throws SQLException {
            return new Major(row.getString("id"),row.getString("college_id"),row.getString("name"));
        }
    }

    public static class FieldDao extends Jdbc {
        public Field find(String id) {
            return one("SELECT * FROM course_fields WHERE id=?",this::read,id);
        }
        public List<Field> findAll() {
            return query("SELECT * FROM course_fields"+ORDER_ID,this::read);
        }
        public boolean nameExists(String name,String exceptId) {
            return exists("SELECT 1 FROM course_fields WHERE name=? AND id<>?",name,exceptId);
        }
        public void save(Field field) {
            try {
                Array options=sqlArray("text",field.options.toArray());
                try {
                    execute("""
                        INSERT INTO course_fields (id,name,type,required,options) VALUES (?,?,?,?,?)
                        ON CONFLICT (id) DO UPDATE SET name=EXCLUDED.name,type=EXCLUDED.type,
                            required=EXCLUDED.required,options=EXCLUDED.options
                        """,field.id,field.name,field.type,field.required,options);
                } finally {
                    options.free();
                }
            } catch (SQLException error) {
                throw new IllegalStateException("PostgreSQL 字段选项写入失败",error);
            }
        }
        public void delete(String id) { execute("DELETE FROM course_fields WHERE id=?",id); }
        private Field read(ResultSet row) throws SQLException {
            Field field=new Field();
            field.id=row.getString("id");
            field.name=row.getString("name");
            field.type=row.getString("type");
            field.required=row.getBoolean("required");
            Array options=row.getArray("options");
            try {
                field.options=List.of((String[])options.getArray());
            } finally {
                options.free();
            }
            return field;
        }
    }

    public static class CourseRows extends Jdbc {
        private static final String SELECT="""
            SELECT course.*, COALESCE(teacher.name,'未分配教师') AS teacher_name, COALESCE(major.name,'') AS major_name
            FROM courses course LEFT JOIN users teacher ON course.teacher_id=teacher.id
            LEFT JOIN majors major ON course.major_id=major.id
            """;

        public Course find(String id) {
            return one(SELECT+" WHERE course.id=?",this::read,id);
        }
        public List<Course> findAll() {
            return query(SELECT+" ORDER BY (course.id ~ '^[0-9]+$'), length(course.id), course.id",this::read);
        }
        public long count() { return count("SELECT COUNT(*) FROM courses"); }
        public boolean usesMajor(String id) { return exists("SELECT 1 FROM courses WHERE major_id=?",id); }
        public boolean usesField(String id) { return exists("SELECT 1 FROM course_field_values WHERE field_id=?",id); }
        public List<String> generalFieldValues(String fieldId) {
            return query("""
                SELECT COALESCE(field.value,'') FROM courses course
                LEFT JOIN course_field_values field ON course.id=field.course_id AND field.field_id=?
                WHERE course.category='GENERAL'
                """,row->row.getString(1),fieldId);
        }
        public List<Map<String,Object>> fieldViews(String id) {
            return query("""
                SELECT field.id,field.name,entry.value FROM course_field_values entry
                JOIN course_fields field ON field.id=entry.field_id WHERE entry.course_id=?
                ORDER BY (field.id ~ '^[0-9]+$'), length(field.id), field.id
                """,row->map("fieldId",row.getString("id"),"name",row.getString("name"),"value",row.getString("value")),id);
        }
        public void insert(Course course) {
            execute("""
                INSERT INTO courses (name,teacher_id,capacity,location,status,category,major_id,grade,nature,
                    day_of_week,start_period,end_period,credits,id)
                VALUES (?,?,?,?,?,?,NULLIF(?,''),?,?,?,?,?,?,?)
                """,columns(course));
            insertFields(course);
        }
        public void update(Course course) {
            execute("""
                UPDATE courses SET name=?,teacher_id=?,capacity=?,location=?,status=?,category=?,
                    major_id=NULLIF(?,''),grade=?,nature=?,day_of_week=?,start_period=?,end_period=?,credits=? WHERE id=?
                """,columns(course));
            execute("DELETE FROM course_field_values WHERE course_id=?",course.id);
            insertFields(course);
        }
        public void delete(String id) { execute("DELETE FROM courses WHERE id=?",id); }
        private Object[] columns(Course course) {
            return new Object[]{course.name,course.teacherId,course.capacity,course.location,course.status,course.category,
                course.majorId,course.grade,course.nature,course.day,course.start,course.end,course.credits,course.id};
        }
        private void insertFields(Course course) {
            course.fields.forEach((fieldId,value)->execute(
                "INSERT INTO course_field_values (course_id,field_id,value) VALUES (?,?,?)",course.id,fieldId,value));
        }
        private Course read(ResultSet row) throws SQLException {
            Course course=new Course();
            course.id=row.getString("id");
            course.name=row.getString("name");
            course.teacherId=Objects.toString(row.getString("teacher_id"),"");
            course.teacherName=row.getString("teacher_name");
            course.majorId=Objects.toString(row.getString("major_id"),"");
            course.majorName=row.getString("major_name");
            course.capacity=row.getInt("capacity");
            course.reserved=row.getInt("reserved");
            course.credits=row.getInt("credits");
            course.location=row.getString("location");
            course.status=row.getString("status");
            course.category=row.getString("category");
            course.grade=row.getInt("grade");
            course.nature=row.getString("nature");
            course.day=row.getInt("day_of_week");
            course.start=row.getInt("start_period");
            course.end=row.getInt("end_period");
            return course;
        }
    }

    public static class EnrollmentDao extends Jdbc {
        private static final String ACTIVE="status IN ('CONFIRMED','WAITING')";

        public List<Enrollment> activeForCourse(String courseId) {
            return query("SELECT * FROM enrollments WHERE course_id=? AND "+ACTIVE+" ORDER BY id",this::read,courseId);
        }
        public Enrollment findActive(String userId,String courseId) {
            return one("SELECT * FROM enrollments WHERE user_id=? AND course_id=? AND "+ACTIVE,this::read,userId,courseId);
        }
        public List<Enrollment> waiting(String courseId) {
            return query("SELECT * FROM enrollments WHERE course_id=? AND status='WAITING' ORDER BY id",this::read,courseId);
        }
        public List<Enrollment> findByUser(String userId) {
            return query("SELECT * FROM enrollments WHERE user_id=? ORDER BY id DESC",this::read,userId);
        }
        public DatabaseJson deletedCourseHistory(Enrollment enrollment) {
            return one("""
                SELECT snapshot || jsonb_build_object('enrollmentId',id::text,'enrollmentStatus',status,
                    'position',0,'message',message,'createdAt',CAST(? AS text))
                FROM enrollments WHERE id=?
                """,row->new DatabaseJson(row.getString(1)),enrollment.createdAt,Long.parseLong(enrollment.id));
        }
        public long count(String courseId,String status) {
            return count("SELECT COUNT(*) FROM enrollments WHERE course_id=? AND status=?",courseId,status);
        }
        public long countStatus(String status) {
            return count("SELECT COUNT(*) FROM enrollments WHERE status=?",status);
        }
        public int position(Enrollment enrollment) {
            return (int)count("SELECT COUNT(*) FROM enrollments WHERE course_id=? AND status='WAITING' AND id<=?",
                enrollment.courseId,Long.parseLong(enrollment.id));
        }
        public boolean hasConflict(String userId,Course course) {
            return exists("""
                SELECT 1 FROM enrollments entry JOIN courses existing ON entry.course_id=existing.id
                WHERE entry.user_id=? AND entry.status='CONFIRMED' AND existing.id<>?
                    AND existing.day_of_week=? AND existing.start_period<=? AND existing.end_period>=?
                """,userId,course.id,course.day,course.end,course.start);
        }
        public void insert(Enrollment enrollment,Map<String,Object> snapshot) {
            execute("""
                INSERT INTO enrollments (id,user_id,course_id,status,message,created_at,snapshot)
                VALUES (?,?,?,?,?,CAST(? AS timestamp),CAST(? AS jsonb))
                """,Long.parseLong(enrollment.id),enrollment.userId,enrollment.courseId,enrollment.status,
                enrollment.message,enrollment.createdAt,json(snapshot));
        }
        public void updateStatus(String id,String status,String message) {
            execute("UPDATE enrollments SET status=?,message=? WHERE id=?",status,message,Long.parseLong(id));
        }
        private Enrollment read(ResultSet row) throws SQLException {
            Enrollment enrollment=new Enrollment();
            enrollment.id=row.getString("id");
            enrollment.userId=row.getString("user_id");
            enrollment.courseId=row.getString("course_id");
            enrollment.status=row.getString("status");
            enrollment.message=row.getString("message");
            enrollment.createdAt=row.getObject("created_at",java.time.LocalDateTime.class).toString();
            return enrollment;
        }
    }

}
