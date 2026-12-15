package com.teemo.testpapergeneration.component;

import org.springframework.web.servlet.HandlerInterceptor;
import javax.servlet.http.*;

/** Admin gate before parsing config/probe bodies; also protects stored credentials from misuse. */
public class AiAdminInterceptor implements HandlerInterceptor {
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        HttpSession session = request.getSession(false);
        if (session != null && "admin".equals(session.getAttribute("user_role"))) return true;
        response.setStatus(403); response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"code\":403,\"msg\":\"仅管理员可管理 AI 配置\",\"data\":null}");
        return false;
    }
}
