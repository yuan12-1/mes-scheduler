package com.mes.scheduler.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 轻量 JWT（HS256），不引第三方 JWT 库：
 * header.payload.signature，签名用 HmacSHA256，密钥取环境变量 MES_JWT_SECRET。
 */
@Component
public class JwtUtil {

    private final ObjectMapper om;
    private final byte[] secret = (System.getenv().getOrDefault("MES_JWT_SECRET",
            "mes-scheduler-demo-secret-please-change-in-prod")).getBytes(StandardCharsets.UTF_8);

    public JwtUtil(ObjectMapper om) {
        this.om = om;
    }

    public String create(Long uid, String username, String role, String displayName, String employeeNo, long ttlSeconds) {
        try {
            long now = System.currentTimeMillis() / 1000;
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("uid", uid);
            payload.put("sub", username);
            payload.put("role", role);
            payload.put("name", displayName);
            payload.put("emp", employeeNo);
            payload.put("iat", now);
            payload.put("exp", now + ttlSeconds);
            String h = b64("{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
            String p = b64(om.writeValueAsBytes(payload));
            return h + "." + p + "." + sign(h + "." + p);
        } catch (Exception e) {
            throw new IllegalStateException("签发令牌失败", e);
        }
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> parse(String token) {
        try {
            String[] part = token.split("\\.");
            if (part.length != 3) {
                return null;
            }
            String expect = sign(part[0] + "." + part[1]);
            if (!java.security.MessageDigest.isEqual(expect.getBytes(StandardCharsets.UTF_8),
                    part[2].getBytes(StandardCharsets.UTF_8))) {
                return null;
            }
            byte[] json = Base64.getUrlDecoder().decode(part[1]);
            Map<String, Object> body = om.readValue(json, Map.class);
            long exp = ((Number) body.get("exp")).longValue();
            if (exp < System.currentTimeMillis() / 1000) {
                return null;
            }
            return body;
        } catch (Exception e) {
            return null;
        }
    }

    private String sign(String data) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret, "HmacSHA256"));
        return b64(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
    }

    private String b64(byte[] b) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }
}
