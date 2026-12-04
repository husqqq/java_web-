package edu.course.controller;

import edu.course.service.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.*;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import static edu.course.service.RequestSupport.*;
import jakarta.servlet.annotation.WebServlet;
import static edu.course.controller.WorkspaceHttp.*;

@WebServlet({"/api/academic","/api/enrollments"})
public class WorkspaceServlet extends HttpServlet {
    private final AcademicService academic=new AcademicService();
    private final EnrollmentService enrollment=new EnrollmentService();

    @Override protected void doGet(HttpServletRequest r,HttpServletResponse p) throws IOException {
        handle(r,p,false);
    }
    @Override protected void doPost(HttpServletRequest r,HttpServletResponse p) throws IOException {
        handle(r,p,true);
    }
    private void handle(HttpServletRequest r,HttpServletResponse p,boolean write) throws IOException {
        respond(r,p,()->{
            var fields=parameters(r);
            String action=fields.getOrDefault("action","");
            if (r.getServletPath().equals("/api/academic"))
                return academic.courses(username(r),write,fields);
            if (!write && action.equals("captcha")) return BrowserLogin.captcha(r,p);
            if (write && action.equals("guest")) {
                Sessions.clear(r);
                BrowserLogin.challenge(r,p);
                HttpSession session=r.getSession(true);
                session.setMaxInactiveInterval(1800);
                session.setAttribute("guest",true);
                return Map.of("guest",true);
            }
            if (write && action.equals("logout")) {
                Sessions.clear(r);
                return Map.of("message","已退出登录");
            }
            String user=username(r);
            var ids=BrowserLogin.guestIds(r);
            Object data=enrollment.execute(user,write,fields,ids);
            if(!write && action.equals("me") && data instanceof Map<?,?> info) {
                HttpSession session=r.getSession(false);
                var result=new java.util.LinkedHashMap<Object,Object>(info);
                synchronized(session) {
                    result.put("mergeResults",session.getAttribute("mergeResults"));
                    session.removeAttribute("mergeResults");
                }
                return result;
            }
            if(user==null && write) BrowserLogin.writeGuestCookie(r,p,ids);
            return data;
        });
    }
}
