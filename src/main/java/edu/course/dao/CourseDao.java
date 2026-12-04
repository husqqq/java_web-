package edu.course.dao;

import edu.course.model.Course;
import edu.course.model.StudentAccount;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

public class CourseDao {
    private Connection connect() throws SQLException {
        String url = System.getenv("COURSE_DB_URL");
        if (url == null || url.isBlank()) {
            throw new IllegalStateException("缺少数据库连接配置");
        }
        // Tomcat 的 DriverManager 可能先于 Web 应用初始化，显式载入 WAR 中的驱动。
        try {
            Class.forName("org.postgresql.Driver");
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException("缺少 PostgreSQL JDBC 驱动");
        }
        return DriverManager.getConnection(url, System.getenv("COURSE_DB_USER"),
                System.getenv("COURSE_DB_PASSWORD"));
    }

    public StudentAccount findStudentById(String studentId) {
        if (studentId == null || studentId.isEmpty()) {
            return null;
        }
        String sql = "SELECT student_id, student_name, password FROM course_lab.students WHERE student_id = ?";
        try (Connection connection = connect();
             PreparedStatement query = connection.prepareStatement(sql)) {
            query.setString(1, studentId);
            try (ResultSet rows = query.executeQuery()) {
                if (!rows.next()) {
                    return null;
                }
                return new StudentAccount(rows.getString("student_id"), rows.getString("student_name"),
                        rows.getString("password"));
            }
        } catch (SQLException e) {
            throw new IllegalStateException("学生账号查询失败");
        }
    }

    public List<Course> findAllCourses() {
        String sql = """
                SELECT course_id, course_name, teacher_name, credits, capacity, remaining
                FROM course_lab.courses ORDER BY course_id
                """;
        try (Connection connection = connect();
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
