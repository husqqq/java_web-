package edu.course.service;

import edu.course.dao.Database;
import edu.course.dao.AcademicDao.*;
import java.util.*;
import java.util.stream.Collectors;
import static edu.course.service.RequestSupport.*;


public class AcademicService {
    static final class BusinessStore extends Store {
        Course course(String id){Course c=courses.find(id); if(c==null)throw new Problem(404,"课程不存在"); return c;}
        long count(Course c,String status){return enrollments.count(c.id,status)+(status.equals("CONFIRMED")?c.reserved:0);}
        boolean eligible(User u,Course c){return (c.grade==0||c.grade==u.grade)&&(!c.category.equals("MAJOR")||c.majorId.equals(u.majorId));}
        boolean conflict(String userId,Course c){return c.day>0&&enrollments.hasConflict(userId,c);}
        int position(Enrollment target){return target.status.equals("WAITING")?enrollments.position(target):0;}
        void promote(Course c){
            if(!c.status.equals("OPEN"))return;
            long remaining=c.capacity-count(c,"CONFIRMED");
            if(remaining<=0)return;
            for(Enrollment e:enrollments.waiting(c.id)){
                if(!eligible(users.find(e.userId),c)) enrollments.updateStatus(e.id,"FAILED","课程范围变化，无法递补");
                else if(conflict(e.userId,c)) enrollments.updateStatus(e.id,"FAILED","递补时与已选课程时间冲突");
                else {
                    enrollments.updateStatus(e.id,"CONFIRMED","候补已自动递补成功");
                    if (--remaining==0) break;
                }
            }
        }
        Object meta(User u){
            Map<String,List<Major>> byCollege=majors.findAll().stream().collect(Collectors.groupingBy(m->m.collegeId));
            return map("colleges",colleges.findAll().stream().map(c->map("id",c.id(),"name",c.name(),
                "majors",byCollege.getOrDefault(c.id(),List.of()).stream().map(Major::view).toList())).toList(),
                "fields",fields.findAll().stream().map(Field::view).toList(),
                "teachers",Set.of("STUDENT","GUEST").contains(u.role)?List.of():users.findTeachers().stream().map(User::view).toList());
        }
    }
    static final BusinessStore DB=new BusinessStore();
    static class Problem extends RequestProblem {
        Problem(int status, String message) { super(status, message); }
    }

    public static String param(Map<String,String> r, String key) { return Objects.toString(r.get(key), "").trim(); }
    static int integer(Map<String,String> r, String key, int min, int max, int fallback) {
        String v=param(r,key);
        if(v.isEmpty()) return fallback;
        try { int n=Integer.parseInt(v); require(n>=min && n<=max,key+" 超出允许范围"); return n; }
        catch(NumberFormatException e) { throw new Problem(400,key+" 必须是整数"); }
    }
    static String text(Map<String,String> r,String key,int max,boolean required) {
        String v=param(r,key); require(!required || !v.isEmpty(),key+" 不能为空");
        require(v.length()<=max,key+" 过长"); return v;
    }
    static void role(User u,String... roles) {
        if(!Arrays.asList(roles).contains(u.role)) throw new Problem(403,"当前账号无权执行此操作");
    }

    public Object courses(String username, boolean write, Map<String,String> r) {
        return Database.transaction(write, () -> {
            User u=identity(username);
            if (write) {
                role(u,"ADMIN","TEACHER");
                return switch(param(r,"action")) {
                    case "save" -> save(r,u);
                    case "delete" -> {
                        Course c=DB.course(param(r,"id")); manage(u,c);
                        require(DB.enrollments.activeForCourse(c.id).isEmpty(),"课程仍有已选或候补学生，不能删除");
                        DB.courses.delete(c.id); yield map("message","课程已删除");
                    }
                    case "collegeSave", "majorSave", "collegeDelete", "majorDelete", "fieldSave", "fieldDelete" -> {
                        role(u,"ADMIN"); yield administration(r);
                    }
                    default -> throw new Problem(400,"未知的修改操作");
                };

            }
            String action=param(r,"action");
            if (u.role.equals("GUEST") && !Set.of("", "list", "meta").contains(action))
                throw new Problem(403,"访客只能浏览课程，不能访问教务管理功能");
            return switch(action) {
                case "", "list" -> list(r,u);
                case "meta" -> DB.meta(u);
                case "roster" -> {
                    Course c=DB.course(param(r,"id")); manage(u,c);
                    yield DB.enrollments.activeForCourse(c.id).stream()
                        .map(e->map("user",DB.users.find(e.userId).view(),"status",e.status,"position",DB.position(e),"createdAt",e.createdAt)).toList();
                }
                case "stats" -> { role(u,"ADMIN"); yield map("studentCount",DB.users.countRole("STUDENT"),
                    "teacherCount",DB.users.countRole("TEACHER"),"courseCount",DB.courses.count(),
                    "confirmedCount",DB.enrollments.countStatus("CONFIRMED"),
                    "waitingCount",DB.enrollments.countStatus("WAITING")); }
                default -> throw new Problem(400,"未知的查询操作");
            };

        });
    }

    static User identity(String username) {
        if (username == null) {
            User guest = new User();
            guest.id="guest"; guest.username="guest"; guest.name="访客"; guest.role="GUEST";
            return guest;
        }
        User user=DB.users.findByUsername(username);
        if(user==null) throw new Problem(401,"请重新登录");
        return user;
    }
    static void manage(User u,Course c) {
        role(u,"ADMIN","TEACHER");
        if(u.role.equals("TEACHER")&&!u.id.equals(c.teacherId)) throw new Problem(403,"只能管理自己的课程");
    }
    Object list(Map<String,String> r,User u) {
        String q=param(r,"q").toLowerCase(Locale.ROOT), category=param(r,"category");
        List<Course> rows=DB.courses.findAll().stream()
            .filter(c->u.role.equals("GUEST") ? c.status.equals("OPEN") : (!u.role.equals("TEACHER")||c.teacherId.equals(u.id)))
            .filter(c->!u.role.equals("STUDENT")||(c.status.equals("OPEN")&&DB.eligible(u,c)))
            .filter(c->category.isEmpty()||c.category.equals(category))
            .filter(c->(c.name+c.teacherName+c.location).toLowerCase(Locale.ROOT).contains(q)).toList();
        int size=integer(r,"size",1,100,9),page=integer(r,"page",1,100000,1);
        int start=(int)Math.min(rows.size(),(long)(page-1)*size);
        return map("items",rows.subList(start,Math.min(start+size,rows.size())).stream().map(c->c.view(DB)).toList(),
            "total",rows.size(),"page",page,"size",size);
    }
    Object save(Map<String,String> r,User u) {
        String id=param(r,"id"); Course old=id.isEmpty()?null:DB.course(id);
        if(old!=null) manage(u,old);
        Course c=new Course(); c.id=old==null?DB.id():old.id;
        c.reserved=old==null?0:old.reserved;
        c.credits=integer(r,"credits",0,30,old==null?3:old.credits);
        c.name=text(r,"name",128,true); c.location=text(r,"location",64,false);
        c.capacity=integer(r,"capacity",1,5000,0); require(c.capacity>0,"请输入容量");
        c.teacherId=u.role.equals("TEACHER")?u.id:param(r,"teacherId");
        User teacher=DB.users.find(c.teacherId); require(teacher!=null&&teacher.role.equals("TEACHER"),"请选择教师");
        c.status=param(r,"status"); require(Set.of("OPEN","CLOSED").contains(c.status),"课程状态不合法");
        c.category=param(r,"category"); require(Set.of("GENERAL","MAJOR").contains(c.category),"课程类型不合法");
        c.grade=integer(r,"grade",2000,2100,0);
        c.day=integer(r,"dayOfWeek",1,7,0); c.start=integer(r,"startPeriod",1,12,0); c.end=integer(r,"endPeriod",1,12,0);
        require((c.day==0&&c.start==0&&c.end==0)||(c.day>0&&c.start>0&&c.end>=c.start),"上课时间必须完整填写，结束节次不能早于开始节次");
        if(c.category.equals("MAJOR")) {
            c.majorId=param(r,"majorId"); Major m=DB.majors.find(c.majorId);
            require(m!=null,"请选择专业"); require(m.collegeId.equals(teacher.collegeId),"专业课教师必须属于该专业的学院");
            c.nature=param(r,"nature"); require(Set.of("REQUIRED","ELECTIVE_REQUIRED").contains(c.nature),"请选择必修或限选");
        } else {
            for(Field f:DB.fields.findAll()) {
                String value=text(r,"field_"+f.id,500,false);
                require(!f.required||!value.isEmpty(),"请填写："+f.name);
                require(value.isEmpty()||!f.type.equals("SELECT")||f.options.contains(value),f.name+" 的值不在选项中");
                if(!value.isEmpty()) c.fields.put(f.id,value);
            }
        }
        List<Enrollment> active=DB.enrollments.activeForCourse(c.id);
        // 先完成所有校验，再原子更新；不允许已确认学生因改时间产生冲突。
        long kept=active.stream().filter(e->e.status.equals("CONFIRMED")&&DB.eligible(DB.users.find(e.userId),c)).count();
        require(c.capacity>=kept+(old==null?0:old.reserved),"容量不能小于仍符合范围的已选人数");
        for(Enrollment e:active) if(e.status.equals("CONFIRMED")&&DB.eligible(DB.users.find(e.userId),c))
            require(!DB.conflict(e.userId,c),"修改时间会导致已选学生课程冲突");
        if (old==null) DB.courses.insert(c);
        else DB.courses.update(c);
        int removed=0;
        for(Enrollment e:active) if(!DB.eligible(DB.users.find(e.userId),c)) {
            DB.enrollments.updateStatus(e.id,"FAILED","课程专业或年级范围已调整，选课已取消");
            removed++;
        }
        DB.promote(c);
        Map<String,Object> result=DB.course(c.id).view(DB); result.put("removedStudentCount",removed); return result;
    }
    Object administration(Map<String,String> r) {
        String action=param(r,"action"),id=param(r,"id");
        switch(action) {
            case "collegeSave" -> {
                if(!id.isEmpty()) require(DB.colleges.find(id)!=null,"学院不存在");
                String name=text(r,"name",64,true);
                require(!DB.colleges.nameExists(name,id),"学院名称重复");
                DB.colleges.save(id.isEmpty()?DB.id():id,name);
            }
            case "majorSave" -> {
                Major old=id.isEmpty()?null:DB.majors.find(id); require(id.isEmpty()||old!=null,"专业不存在");
                String college=param(r,"collegeId"),name=text(r,"name",64,true); require(DB.colleges.find(college)!=null,"学院不存在");
                require(!DB.majors.nameExists(college,name,id),"专业名称重复");
                if(old!=null&&!old.collegeId.equals(college)) {
                    require(!DB.users.usesMajor(id),"专业已有学生，不能更换学院");
                    require(!DB.courses.usesMajor(id),"专业已有课程，不能更换学院");
                }
                String majorId=id.isEmpty()?DB.id():id;
                DB.majors.save(new Major(majorId,college,name));
            }
            case "collegeDelete" -> {
                require(DB.colleges.find(id)!=null,"学院不存在");
                require(!DB.majors.usesCollege(id)&&!DB.users.usesCollege(id),"学院仍被专业或教师使用");
                DB.colleges.delete(id);
            }
            case "majorDelete" -> {
                require(DB.majors.find(id)!=null,"专业不存在");
                require(!DB.users.usesMajor(id)&&!DB.courses.usesMajor(id),"专业仍被学生或课程使用");
                DB.majors.delete(id);
            }
            case "fieldSave" -> {
                Field old=id.isEmpty()?null:DB.fields.find(id); require(id.isEmpty()||old!=null,"字段不存在");
                Field f=new Field(); f.id=old==null?DB.id():old.id; f.name=text(r,"name",64,true); f.type=param(r,"fieldType");
                require(!DB.fields.nameExists(f.name,f.id),"字段名称重复");
                require(Set.of("TEXT","SELECT").contains(f.type),"字段类型不合法"); f.required=param(r,"required").equals("true");
                f.options=Arrays.stream(param(r,"options").split("[\\r\\n,，]+" )).map(String::trim).filter(x->!x.isEmpty()).distinct().toList();
                require(!f.type.equals("SELECT")||!f.options.isEmpty(),"选择字段至少需要一个选项");
                for(String v:DB.courses.generalFieldValues(f.id)) {
                    require(!f.required||!v.isEmpty(),"现有通识课缺少该字段，请先补全后再设为必填");
                    require(v.isEmpty()||!f.type.equals("SELECT")||f.options.contains(v),"现有课程使用的值不在新选项中");
                }
                DB.fields.save(f);
            }
            case "fieldDelete" -> {
                require(DB.fields.find(id)!=null,"字段不存在");
                require(!DB.courses.usesField(id),"字段已被课程使用，不能删除");
                DB.fields.delete(id);
            }
            default -> throw new Problem(400,"未知操作");
        }
        return map("message","已保存");
    }

}
