package edu.course.controller;

import edu.course.model.Course;
import edu.course.model.Student;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.stream.Collectors;

final class ApiResponse {
    private ApiResponse() {}

    static void send(HttpServletResponse response, int status, String code, String message, String data)
            throws IOException {
        response.setStatus(status);
        response.setContentType("application/json; charset=UTF-8");
        response.setHeader("Cache-Control", "no-store");
        response.getWriter().write("{\"code\":" + quote(code) + ",\"message\":" + quote(message)
                + ",\"data\":" + data + "}");
    }

    static void internalError(HttpServletResponse response) throws IOException {
        send(response, 500, "INTERNAL_ERROR", "服务器内部错误", "null");
    }

    static String student(Student student) {
        return "{\"studentId\":" + quote(student.studentId())
                + ",\"studentName\":" + quote(student.studentName()) + "}";
    }

    static String courses(List<Course> courses) {
        return courses.stream().map(course -> "{\"courseId\":" + quote(course.courseId())
                + ",\"courseName\":" + quote(course.courseName())
                + ",\"teacherName\":" + quote(course.teacherName())
                + ",\"credits\":" + course.credits() + ",\"capacity\":" + course.capacity()
                + ",\"remaining\":" + course.remaining() + "}").collect(Collectors.joining(",", "[", "]"));
    }

    private static String quote(String value) {
        StringBuilder result = new StringBuilder("\"");
        for (char ch : value.toCharArray()) {
            switch (ch) {
                case '"' -> result.append("\\\"");
                case '\\' -> result.append("\\\\");
                case '\n' -> result.append("\\n");
                case '\r' -> result.append("\\r");
                case '\t' -> result.append("\\t");
                default -> {
                    if (ch < 0x20) {
                        result.append(String.format("\\u%04x", (int) ch));
                    } else {
                        result.append(ch);
                    }
                }
            }
        }
        return result.append('"').toString();
    }
}
