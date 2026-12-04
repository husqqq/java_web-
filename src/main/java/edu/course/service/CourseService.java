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
        if (account == null || !password.equals(account.password())) {
            return null;
        }
        return new Student(account.studentId(), account.studentName());
    }

    public List<Course> getAvailableCourses() {
        return dao.findAllCourses().stream().filter(course -> course.remaining() > 0).toList();
    }
}
