package edu.course.service;

import edu.course.dao.CourseDao;
import edu.course.model.Course;
import edu.course.model.Student;
import edu.course.model.StudentAccount;
import java.util.List;
import java.util.Objects;

public class CourseService {
    private final CourseDao dao;

    public CourseService(CourseDao dao) {
        this.dao = Objects.requireNonNull(dao);
    }

    public Student login(String studentId, String password) {
        if (studentId == null || studentId.isBlank() || password == null || password.isBlank()) {
            return null;
        }
        StudentAccount account = dao.findStudentById(studentId);
        if (account == null || !matches(password, account.password())) {
            return null;
        }
        return new Student(account.studentId(), account.studentName());
    }

    private boolean matches(String password, String stored) {
        if (stored.equals("disabled")) return false;
        if (stored.startsWith("$2")) return stored.equals(dao.legacyDigest(password, stored));
        if (stored.contains(":")) return Passwords.matches(password, stored);
        return stored.equals(password);
    }

    public List<Course> getAvailableCourses() {
        return dao.findAllCourses().stream().filter(course -> course.remaining() > 0).toList();
    }
}
