package com.mes.scheduler.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mes.scheduler.common.R;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Map;

/** 认证拦截：/api/** 除登录外都要带 Bearer 令牌，解析后写入 request 属性。 */
@Component
public class AuthInterceptor implements HandlerInterceptor {

    private final JwtUtil jwtUtil;
    private final ObjectMapper om;

    public AuthInterceptor(JwtUtil jwtUtil, ObjectMapper om) {
        this.jwtUtil = jwtUtil;
        this.om = om;
    }

    @Override
    public boolean preHandle(HttpServletRequest req, HttpServletResponse resp, Object handler) throws Exception {
        if ("OPTIONS".equalsIgnoreCase(req.getMethod())) {
            return true;
        }
        String auth = req.getHeader("Authorization");
        if (auth != null && auth.startsWith("Bearer ")) {
            Map<String, Object> claims = jwtUtil.parse(auth.substring(7).trim());
            if (claims != null) {
                req.setAttribute("uid", claims.get("uid"));
                req.setAttribute("username", claims.get("sub"));
                req.setAttribute("role", claims.get("role"));
                req.setAttribute("displayName", claims.get("name"));
                req.setAttribute("employeeNo", claims.get("emp"));
                String role = String.valueOf(claims.get("role"));
                if (!allow(req.getMethod(), req.getRequestURI(), role)) {
                    resp.setStatus(403);
                    resp.setContentType("application/json;charset=UTF-8");
                    resp.getWriter().write(om.writeValueAsString(R.fail(40301, "当前角色无权执行该操作")));
                    return false;
                }
                return true;
            }
        }
        resp.setStatus(401);
        resp.setContentType("application/json;charset=UTF-8");
        R<Void> body = R.fail(40101, "未登录或登录已过期");
        resp.getWriter().write(om.writeValueAsString(body));
        return false;
    }

    /** 写操作按角色控制：admin 全部；planner 可排产/派工/报工/质检入库；worker 只能报工。 */
    private boolean allow(String method, String uri, String role) {
        if ("GET".equalsIgnoreCase(method) || "OPTIONS".equalsIgnoreCase(method)) {
            return true;
        }
        if ("ADMIN".equals(role)) {
            return true;
        }
        if (uri.startsWith("/api/production/report")) {
            return "PLANNER".equals(role) || "WORKER".equals(role);
        }
        if ("PLANNER".equals(role)) {
            if (uri.startsWith("/api/sched/")) return true;
            if (uri.startsWith("/api/production/dispatch/")) return true;
            if (uri.startsWith("/api/production/check")) return true;
            if (uri.startsWith("/api/production/inbound")) return true;
            return false;
        }
        return false;
    }
}
