package edu.course.controller;

import edu.course.dao.CourseDao;
import edu.course.model.Student;
import edu.course.service.CourseService;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;

@WebServlet("/api/login")
public class LoginServlet extends HttpServlet {
    private final CourseService service = new CourseService(new CourseDao());

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) throws IOException {
        try {
            invalidateSession(request);
            request.setCharacterEncoding("UTF-8");
            String type = request.getContentType();
            if (request.getQueryString() != null || type == null
                    || !"application/x-www-form-urlencoded".equalsIgnoreCase(type.split(";", 2)[0].trim())) {
                invalidParameters(response);
                return;
            }
            String studentId = singleValue(request, "studentId");
            String password = singleValue(request, "password");
            if (studentId == null || password == null) {
                invalidParameters(response);
                return;
            }
            Student student = service.login(studentId, password);
            if (student == null) {
                ApiResponse.send(response, 401, "INVALID_CREDENTIALS", "学号或密码错误", "null");
                return;
            }
            HttpSession session = request.getSession(true);
            session.setMaxInactiveInterval(1800);
            session.setAttribute("studentId", student.studentId());
            ApiResponse.send(response, 200, "SUCCESS", "登录成功", ApiResponse.student(student));
        } catch (RuntimeException e) {
            invalidateSession(request);
            log("登录处理失败 (" + e.getClass().getSimpleName() + ")");
            ApiResponse.internalError(response);
        }
    }

    private static String singleValue(HttpServletRequest request, String name) {
        String[] values = request.getParameterValues(name);
        return values != null && values.length == 1 && !values[0].isBlank() ? values[0] : null;
    }

    private static void invalidParameters(HttpServletResponse response) throws IOException {
        ApiResponse.send(response, 400, "INVALID_PARAMETER", "学号和密码参数无效", "null");
    }

    private static void invalidateSession(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
    }
}
