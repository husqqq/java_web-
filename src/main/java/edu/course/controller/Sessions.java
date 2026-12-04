package edu.course.controller;

import jakarta.servlet.annotation.WebListener;
import jakarta.servlet.http.*;
import java.util.concurrent.ConcurrentHashMap;

@WebListener
public class Sessions implements HttpSessionListener {
    private static final ConcurrentHashMap<String,HttpSession> active=new ConcurrentHashMap<>();

    static void clear(HttpServletRequest request) {
        HttpSession old=request.getSession(false);
        if(old!=null) invalidate(old);
    }
    private static void invalidate(HttpSession session) {
        try { session.invalidate(); }
        catch (IllegalStateException alreadyInvalidated) { /* 并发登录或超时已经使会话失效 */ }
    }
    static void bind(HttpSession session,String id) {
        session.setMaxInactiveInterval(1800);
        session.setAttribute("studentId",id);
        HttpSession previous=active.put(id,session);
        if(previous!=null && previous!=session) invalidate(previous);
    }
    @Override public void sessionDestroyed(HttpSessionEvent event) {
        HttpSession session=event.getSession();
        Object name=session.getAttribute("studentId");
        if(name instanceof String id) active.remove(id,session);
    }
}
