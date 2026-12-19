package com.hzx.market.config;

import jakarta.servlet.http.*;
import java.util.UUID;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.*;
import static com.hzx.market.common.Api.error;

@Configuration
public class SessionGuard implements WebMvcConfigurer, HandlerInterceptor {
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(this);
    }

    public static String token(HttpSession session) {
        synchronized (session) {
            if (session.getAttribute("csrf") == null) session.setAttribute("csrf", UUID.randomUUID().toString());
            return (String) session.getAttribute("csrf");
        }
    }

    public static long user(HttpSession session) {
        Long id = (Long) session.getAttribute("uid");
        if (id == null) throw error(401,"LOGIN_REQUIRED","请先登录");
        return id;
    }

    @Override
    public boolean preHandle(HttpServletRequest req, HttpServletResponse res, Object handler) {
        res.setHeader("Cache-Control","no-store");
        res.setHeader("X-Content-Type-Options","nosniff");
        if ("GET".equals(req.getMethod()) || "HEAD".equals(req.getMethod())) return true;
        String origin = req.getHeader("Origin");
        String expected = req.getScheme() + "://" + req.getHeader("Host");
        if (origin != null && !origin.equalsIgnoreCase(expected))
            throw error(403,"FORBIDDEN","请求来源不匹配");
        HttpSession session = req.getSession(false);
        if (session == null || !token(session).equals(req.getHeader("X-CSRF-Token")))
            throw error(403,"SESSION_EXPIRED","会话已更新，请刷新页面后重试");
        return true;
    }
}
