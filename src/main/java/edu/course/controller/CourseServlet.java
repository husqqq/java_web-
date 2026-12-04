package edu.course.controller;

import edu.course.dao.CourseDao;
import edu.course.service.CourseService;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;

@WebServlet("/api/courses")
public class CourseServlet extends HttpServlet {
    private final CourseService service = new CourseService(new CourseDao());

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
        try {
            HttpSession session = request.getSession(false);
            if (session == null || !(session.getAttribute("studentId") instanceof String id) || id.isBlank()) {
                ApiResponse.send(response, 401, "UNAUTHORIZED", "请先登录", "null");
                return;
            }
            ApiResponse.send(response, 200, "SUCCESS", "查询成功",
                    ApiResponse.courses(service.getAvailableCourses()));
        } catch (RuntimeException e) {
            log("课程查询失败 (" + e.getClass().getSimpleName() + ")");
            ApiResponse.internalError(response);
        }
    }
}
