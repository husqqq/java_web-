package edu.course.service;

import edu.course.dao.Database;
import edu.course.dao.AcademicDao.*;
import java.util.*;
import java.util.stream.Collectors;
import static edu.course.service.RequestSupport.*;
import static edu.course.service.AcademicService.*;

public class EnrollmentService {
    public record HistorySnapshot(String json) {}

    static Enrollment select(User user,Course course) {
        DB.promote(course);
        Enrollment enrollment=new Enrollment();
        enrollment.id=DB.id();
        enrollment.userId=user.id;
        enrollment.courseId=course.id;
        enrollment.status=DB.count(course,"CONFIRMED")<course.capacity?"CONFIRMED":"WAITING";
        enrollment.message=enrollment.status.equals("WAITING")?"课程已满，已加入候补":"选课成功";
        DB.enrollments.insert(enrollment,course.view(DB));
        return enrollment;
    }

    public static List<Map<String,Object>> mergeGuestCourses(Collection<String> courseIds, User u) {
        List<Map<String,Object>> results=new ArrayList<>();
        for(String id:courseIds) {
            Course c=DB.courses.find(id); String reason=null;
            if(c==null) reason="课程不存在";
            else if(!c.status.equals("OPEN")) reason="课程未开放";
            else if(!DB.eligible(u,c)) reason="不符合专业或年级要求";
            else if(DB.enrollments.findActive(u.id,id)!=null) reason="已有选课或候补";
            else if(DB.conflict(u.id,c)) reason="与已选课程时间冲突";
            if(reason!=null) { results.add(map("courseId",id,"name",c==null?id:c.name,"status","SKIPPED","message",reason)); continue; }
            Enrollment e=select(u,c);
            results.add(map("courseId",id,"name",c.name,"status",e.status,"position",DB.position(e),"message",e.message));
        }
        return results;
    }

    public List<Map<String,Object>> merge(String username, Collection<String> ids) {
        if(ids.isEmpty()) return List.of();
        return Database.transaction(true, () -> {
            User user=identity(username);
            return user.role.equals("STUDENT") ? mergeGuestCourses(ids,user) : List.of();
        });
    }
    public Object execute(String username, boolean write, Map<String,String> r, LinkedHashSet<String> guestCourses) {
        return Database.transaction(write, () -> {
            User u=identity(username);
            String action=param(r,"action");
            if(write) {
                return switch(action) {
                    case "createUser" -> {role(u,"ADMIN");yield createUser(r);}
                    case "select" -> {
                        role(u,"STUDENT","GUEST");Course c=DB.course(param(r,"courseId"));
                        if(u.role.equals("GUEST")) yield guestSelect(guestCourses,c);
                        require(c.status.equals("OPEN"),"课程未开放");require(DB.eligible(u,c),"不符合课程的专业或年级要求");
                        require(DB.enrollments.findActive(u.id,c.id)==null,"请勿重复选课或候补");
                        require(!DB.conflict(u.id,c),"与已选课程时间冲突");
                        Enrollment e=select(u,c);
                        yield map("status",e.status,"position",DB.position(e),"message",e.message);
                    }
                    case "drop" -> {
                        role(u,"STUDENT","GUEST");Course c=DB.course(param(r,"courseId"));
                        if(u.role.equals("GUEST")) {
                            var ids=guestCourses;
                            require(ids.remove(c.id),"尚未选课");
                            yield map("message","已移除待选课程");
                        }
                        Enrollment e=DB.enrollments.findActive(u.id,c.id);
                        require(e!=null,"尚未选课或已取消");
                        DB.enrollments.updateStatus(e.id,"DROPPED","已退课 / 取消候补");
                        DB.promote(c);yield map("message","已取消，候补队列已自动更新");
                    }
                    default -> throw new Problem(400,"未知的修改操作");
                };

            }
            return switch(param(r,"action")) {
                case "me" -> u.view();
                case "mine", "" -> {
                    role(u,"STUDENT","GUEST");
                    if (u.role.equals("GUEST")) yield guestMine(guestCourses);
                    yield DB.enrollments.findByUser(u.id).stream().map(this::enrollmentView).toList();
                }
                case "users" -> {role(u,"ADMIN");yield DB.users.findAll().stream().map(User::view).toList();}
                default -> throw new Problem(400,"未知的查询操作");
            };

        });
    }
    private Object enrollmentView(Enrollment enrollment) {
        if(enrollment.courseId==null) return new HistorySnapshot(DB.enrollments.deletedCourseHistory(enrollment).text());
        Map<String,Object> result=DB.course(enrollment.courseId).view(DB);
        result.put("enrollmentId",enrollment.id);
        result.put("enrollmentStatus",enrollment.status);
        result.put("position",DB.position(enrollment));
        result.put("message",enrollment.message);
        result.put("createdAt",enrollment.createdAt);
        return result;
    }

    private Object guestSelect(LinkedHashSet<String> ids,Course c) {
        require(c.status.equals("OPEN"),"课程未开放");
        require(!ids.contains(c.id),"请勿重复选择");
        require(ids.size()<100,"待选课程已达上限");
        ids.add(c.id); 
        return map("status","PENDING","message","已加入待选，登录后合并");
    }
    private Object guestMine(Collection<String> ids) {
        List<Map<String,Object>> rows=new ArrayList<>();
        for(String id:ids) {
            Course c=DB.courses.find(id); if(c==null) continue;
            Map<String,Object> row=c.view(DB); row.put("enrollmentStatus","PENDING");
            row.put("position",0); row.put("message","登录后合并"); row.put("createdAt",""); rows.add(row);
        }
        return rows;
    }
    Object createUser(Map<String,String> r) {
        User u=new User();u.id=DB.id();u.username=param(r,"username");
        require(u.username.matches("[A-Za-z0-9_]{3,32}"),"用户名需为 3–32 位字母、数字或下划线");
        require(DB.users.findByUsername(u.username)==null,"用户名已存在");
        String password=Objects.toString(r.get("password"),"");require(password.length()>=6&&password.length()<=64,"密码需为 6–64 位");
        u.name=text(r,"realName",64,true);u.role=param(r,"role");require(Set.of("STUDENT","TEACHER").contains(u.role),"只能创建学生或教师账号");
        if(u.role.equals("STUDENT")){u.majorId=param(r,"majorId");require(DB.majors.find(u.majorId)!=null,"请选择专业");u.grade=integer(r,"grade",2000,2100,0);require(u.grade>0,"请输入学生年级");}
        else {u.collegeId=param(r,"collegeId");require(DB.colleges.find(u.collegeId)!=null,"请选择学院");}
        u.passwordHash=Passwords.hash(password);
        DB.users.insert(u);return DB.users.find(u.id).view();
    }
}
