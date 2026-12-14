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
                return true;
            }
        }
        resp.setStatus(401);
        resp.setContentType("application/json;charset=UTF-8");
        R<Void> body = R.fail(40101, "未登录或登录已过期");
        resp.getWriter().write(om.writeValueAsString(body));
        return false;
    }
}
