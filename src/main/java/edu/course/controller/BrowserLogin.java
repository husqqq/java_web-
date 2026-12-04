package edu.course.controller;

import edu.course.service.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.*;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import static edu.course.service.RequestSupport.*;
final class BrowserLogin {
    private static final String GUEST_COOKIE="guest_courses";
    private static final String CAPTCHA_COOKIE="xuanke_captcha";
    private static final int GUEST_LIMIT=100;
    static Object captcha(HttpServletRequest r,HttpServletResponse p) {
        var captcha=CaptchaService.createCaptcha(cookieToken(r,CAPTCHA_COOKIE));
        loginCookie(r,p,CAPTCHA_COOKIE,captcha.browserToken(),CaptchaService.CAPTCHA_TTL_SECONDS);
        return captcha.data();
    }
    static void challenge(HttpServletRequest r,HttpServletResponse p) {
        String token=cookieToken(r,CAPTCHA_COOKIE);
        loginCookie(r,p,CAPTCHA_COOKIE,"",0);
        CaptchaService.validateCaptcha(token,r.getParameter("captchaId"),r.getParameter("captchaAnswer"));
    }
    public static LinkedHashSet<String> guestIds(HttpServletRequest r) {
        LinkedHashSet<String> ids=new LinkedHashSet<>();
        Cookie[] cookies=r.getCookies();
        if(cookies!=null) for(Cookie cookie:cookies) if(GUEST_COOKIE.equals(cookie.getName())) {
            for(String id:cookie.getValue().split("\\.")) {
                if(id.matches("[A-Za-z0-9_-]{1,32}") && ids.size()<GUEST_LIMIT) ids.add(id);
            }
            break;
        }
        return ids;
    }
    public static void writeGuestCookie(HttpServletRequest r,HttpServletResponse p,LinkedHashSet<String> ids) {
        Cookie cookie=new Cookie(GUEST_COOKIE,String.join(".",ids));
        cookie.setPath(r.getContextPath().isEmpty()?"/":r.getContextPath());
        cookie.setHttpOnly(true); cookie.setSecure(r.isSecure());
        cookie.setMaxAge(ids.isEmpty()?0:365*24*60*60); cookie.setAttribute("SameSite","Lax");
        p.addCookie(cookie);
    }
    private static String cookieToken(HttpServletRequest request, String name) {
        Cookie[] cookies = request.getCookies();
        if (cookies != null) {
            for (Cookie cookie : cookies) {
                if (cookie.getName().equals(name) && cookie.getValue().matches("[A-Za-z0-9_-]{43}")) {
                    return cookie.getValue();
                }
            }
        }
        return null;
    }

    private static void loginCookie(HttpServletRequest request, HttpServletResponse response,
                                    String name, String token, int maxAge) {
        Cookie cookie = new Cookie(name, token);
        cookie.setPath(request.getContextPath().isEmpty() ? "/" : request.getContextPath());
        cookie.setHttpOnly(true);
        cookie.setSecure(request.isSecure());
        cookie.setAttribute("SameSite", "Lax");
        cookie.setMaxAge(maxAge);
        response.addCookie(cookie);
    }
}
