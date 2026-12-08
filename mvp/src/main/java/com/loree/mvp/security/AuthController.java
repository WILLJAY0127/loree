package com.loree.mvp.security;

import com.loree.mvp.config.LoreeProperties;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseBody;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;

/**
 * 访问口令登录、登出与会话状态。
 */
@Controller
public class AuthController {

    private final LoreeProperties properties;
    private final LoginRateLimiter rateLimiter;

    public AuthController(LoreeProperties properties, LoginRateLimiter rateLimiter) {
        this.properties = properties;
        this.rateLimiter = rateLimiter;
    }

    @GetMapping("/login")
    public String loginPage() {
        return "forward:/login.html";
    }

    @PostMapping("/api/auth/login")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> login(@Valid @RequestBody LoginRequest body,
                                                     HttpServletRequest request) {
        String clientIp = clientIp(request);
        if (rateLimiter.isBlocked(clientIp)) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                    .body(Map.of("error", "TOO_MANY_ATTEMPTS", "message", "尝试过于频繁，请稍后再试"));
        }

        if (!passwordMatches(body.password())) {
            rateLimiter.recordFailure(clientIp);
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "INVALID_PASSWORD", "message", "口令错误"));
        }

        rateLimiter.reset(clientIp);
        HttpSession existing = request.getSession(false);
        if (existing != null) {
            existing.invalidate();
        }
        request.getSession(true).setAttribute(AccessPasswordFilter.SESSION_ATTRIBUTE, Boolean.TRUE);
        return ResponseEntity.ok(Map.of("authenticated", true));
    }

    @PostMapping("/api/auth/logout")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> logout(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        return ResponseEntity.ok(Map.of("authenticated", false));
    }

    @GetMapping("/api/auth/session")
    @ResponseBody
    public Map<String, Object> session(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        boolean authenticated = session != null
                && Boolean.TRUE.equals(session.getAttribute(AccessPasswordFilter.SESSION_ATTRIBUTE));
        return Map.of("authenticated", authenticated);
    }

    private boolean passwordMatches(String input) {
        byte[] expected = properties.getAccessPassword().getBytes(StandardCharsets.UTF_8);
        byte[] actual = input.getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(expected, actual);
    }

    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    public record LoginRequest(@NotBlank String password) {
    }
}
