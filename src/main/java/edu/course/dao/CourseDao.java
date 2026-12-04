package edu.course.dao;

import edu.course.model.Course;
import edu.course.model.StudentAccount;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

public class CourseDao {
    public StudentAccount findStudentById(String studentId) {
        if (studentId == null || studentId.isEmpty()) {
            return null;
        }
        String sql = "SELECT username AS student_id,name AS student_name,password_hash AS password FROM xuanke_servlet.users WHERE username COLLATE \"C\" = ?";
        try (Connection connection = Database.open();
             PreparedStatement query = connection.prepareStatement(sql)) {
            query.setString(1, studentId);
            try (ResultSet rows = query.executeQuery()) {
                if (!rows.next()) {
                    return null;
                }
                return new StudentAccount(rows.getString("student_id"), rows.getString("student_name"),
                        rows.getString("password").replaceFirst("^plain:", ""));
            }
        } catch (SQLException e) {
            throw new IllegalStateException("学生账号查询失败");
        }
    }

    public String legacyDigest(String password, String hash) {
        try (Connection connection = Database.open();
             PreparedStatement query = connection.prepareStatement("SELECT public.crypt(?, ?)")) {
            query.setString(1, password);
            query.setString(2, "$2a$" + hash.substring(4));
            try (ResultSet rows = query.executeQuery()) {
                rows.next();
                String digest = rows.getString(1);
                return hash.substring(0, 4) + digest.substring(4);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("旧账号密码校验失败");
        }
    }

    public List<Course> findAllCourses() {
        String sql = """
                SELECT c.id AS course_id,c.name AS course_name,COALESCE(t.name,'未分配教师') AS teacher_name,COALESCE(c.credits,0) AS credits,c.capacity,
                       c.capacity-c.reserved-(SELECT count(*) FROM xuanke_servlet.enrollments e
                         WHERE e.course_id=c.id AND e.status='CONFIRMED') AS remaining
                FROM xuanke_servlet.courses c LEFT JOIN xuanke_servlet.users t ON t.id=c.teacher_id
                ORDER BY c.id COLLATE "C"
                """;
        try (Connection connection = Database.open();
             PreparedStatement query = connection.prepareStatement(sql);
             ResultSet rows = query.executeQuery()) {
            List<Course> courses = new ArrayList<>();
            while (rows.next()) {
                courses.add(new Course(rows.getString("course_id"), rows.getString("course_name"),
                        rows.getString("teacher_name"), rows.getInt("credits"), rows.getInt("capacity"),
                        rows.getInt("remaining")));
            }
            return courses;
        } catch (SQLException e) {
            throw new IllegalStateException("课程查询失败");
        }
    }
}
