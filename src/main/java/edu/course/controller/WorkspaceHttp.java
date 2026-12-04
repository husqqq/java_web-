package edu.course.controller;

import edu.course.service.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.*;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import static edu.course.service.RequestSupport.*;
final class WorkspaceHttp {
    static class Problem extends RequestProblem {
        Problem(int status, String message) { super(status, message); }
    }

    static Map<String,Object> map(Object... values) {
        return RequestSupport.map(values);
    }
    // 不依赖 Jackson/Gson；统一转义 JSON 字符串，也用于处理用户输入中的引号和控制字符。
    static String json(Object obj) {
        if (obj == null) return "null";
        if (obj instanceof EnrollmentService.HistorySnapshot value) return value.json();
        if (obj instanceof Number || obj instanceof Boolean) return obj.toString();
        if (obj instanceof Map<?,?> m) return m.entrySet().stream()
            .map(e -> json(e.getKey().toString())+":"+json(e.getValue())).collect(Collectors.joining(",","{","}"));
        if (obj instanceof Collection<?> c) return c.stream().map(WorkspaceHttp::json).collect(Collectors.joining(",","[","]"));
        StringBuilder s = new StringBuilder("\"");
        for (char c : obj.toString().toCharArray()) {
            switch(c) {
                case '"' -> s.append("\\\""); case '\\' -> s.append("\\\\");
                case '\n' -> s.append("\\n"); case '\r' -> s.append("\\r"); case '\t' -> s.append("\\t");
                default -> { if(c < 32) s.append(String.format("\\u%04x",(int)c)); else s.append(c); }
            }
        }
        return s.append('"').toString();
    }
    public static String param(HttpServletRequest r, String key) { return Objects.toString(r.getParameter(key), "").trim(); }
    static void respond(HttpServletRequest r,HttpServletResponse p,Supplier<Object> operation) throws IOException {
        r.setCharacterEncoding("UTF-8"); p.setCharacterEncoding("UTF-8");
        p.setContentType("application/json;charset=UTF-8"); p.setHeader("Cache-Control","no-store");
        String origin=r.getHeader("Origin");
        Set<String> allowed=Set.of("http://127.0.0.1:5173","http://localhost:5173");
        String self=r.getScheme()+"://"+r.getServerName()+((r.getServerPort()==80||r.getServerPort()==443)?"":":"+r.getServerPort());
        if(origin!=null && !origin.equals(self) && !allowed.contains(origin)) {
            p.setStatus(403); p.getWriter().write(json(map("ok",false,"message","不允许的请求来源"))); return;
        }
        if(origin!=null) { p.setHeader("Access-Control-Allow-Origin",origin); p.setHeader("Access-Control-Allow-Credentials","true"); p.setHeader("Vary","Origin"); }
        p.setHeader("Access-Control-Allow-Methods","GET, POST, OPTIONS");
        p.setHeader("Access-Control-Allow-Headers","Content-Type");
        if("OPTIONS".equals(r.getMethod())) { p.setStatus(204); return; }
        try {
            String body=json(map("ok",true,"data",operation.get()));
            p.getWriter().write(body);
        } catch(RequestProblem e) { p.setStatus(e.status); p.getWriter().write(json(map("ok",false,"message",e.getMessage()))); }
        catch(Exception e) { r.getServletContext().log("工作台请求失败：" + e.getClass().getSimpleName()); p.setStatus(500); p.getWriter().write(json(map("ok",false,"message","服务器处理失败，请查看 Tomcat 日志"))); }
    }

    static String username(HttpServletRequest r) {
        HttpSession session=r.getSession(false);
        if (session!=null) {
            if (session.getAttribute("studentId") instanceof String id) return id;
            if (Boolean.TRUE.equals(session.getAttribute("guest"))) return null;
        }
        throw new Problem(401,"会话已结束，请重新登录");
    }
    static Map<String,String> parameters(HttpServletRequest r) {
        Map<String,String> fields=new HashMap<>();
        r.getParameterMap().forEach((key,values)->fields.put(key,values[0]));
        return fields;
    }
}
