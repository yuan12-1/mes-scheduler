package com.mes.scheduler.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.mes.scheduler.auth.JwtUtil;
import com.mes.scheduler.common.BizException;
import com.mes.scheduler.common.R;
import com.mes.scheduler.entity.SysUser;
import com.mes.scheduler.mapper.SysUserMapper;
import jakarta.annotation.PostConstruct;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/** 认证接口：登录发 JWT，/me 返回当前用户；启动时初始化三个演示账号。 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final SysUserMapper userMapper;
    private final JwtUtil jwtUtil;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    public AuthController(SysUserMapper userMapper, JwtUtil jwtUtil) {
        this.userMapper = userMapper;
        this.jwtUtil = jwtUtil;
    }

    /** 首次启动写入演示账号：admin/123456、planner/123456、worker/123456 */
    @PostConstruct
    public void seed() {
        seedUser("admin", "管理员", "ADMIN", null);
        seedUser("planner", "排产员", "PLANNER", null);
        seedUser("worker", "张伟", "WORKER", "E001");
    }

    private void seedUser(String username, String name, String role, String employeeNo) {
        SysUser exist = userMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, username).last("LIMIT 1"));
        if (exist != null) {
            if (employeeNo != null && !employeeNo.equals(exist.getEmployeeNo())) {
                exist.setEmployeeNo(employeeNo);
                exist.setDisplayName(name);
                userMapper.updateById(exist);
            }
            return;
        }
        SysUser u = new SysUser();
        u.setUsername(username);
        u.setPasswordHash(encoder.encode("123456"));
        u.setDisplayName(name);
        u.setRole(role);
        u.setEmployeeNo(employeeNo);
        u.setStatus(1);
        userMapper.insert(u);
    }

    @PostMapping("/login")
    public R<Map<String, Object>> login(@RequestBody Map<String, String> body) {
        String username = body.getOrDefault("username", "").trim();
        String password = body.getOrDefault("password", "");
        SysUser u = userMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, username).last("LIMIT 1"));
        if (u == null || !encoder.matches(password, u.getPasswordHash())) {
            throw BizException.paramInvalid("用户名或密码错误");
        }
        if (u.getStatus() == null || u.getStatus() != 1) {
            throw BizException.paramInvalid("账号已停用");
        }
        String token = jwtUtil.create(u.getId(), u.getUsername(), u.getRole(), u.getDisplayName(), u.getEmployeeNo(), 8 * 3600);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("token", token);
        data.put("username", u.getUsername());
        data.put("displayName", u.getDisplayName());
        data.put("role", u.getRole());
        data.put("employeeNo", u.getEmployeeNo());
        data.put("expiresIn", 8 * 3600);
        return R.ok(data);
    }

    @GetMapping("/me")
    public R<Map<String, Object>> me(HttpServletRequest req) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("username", req.getAttribute("username"));
        data.put("displayName", req.getAttribute("displayName"));
        data.put("role", req.getAttribute("role"));
        data.put("employeeNo", req.getAttribute("employeeNo"));
        return R.ok(data);
    }
}
