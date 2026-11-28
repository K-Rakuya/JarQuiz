package com.jarquiz.web;

import com.jarquiz.account.HostAccount;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

final class SessionAuth {
    private static final String ATTR_HOST_ID = "jarquiz_host_id";
    private static final String ATTR_HOST_NAME = "jarquiz_host_name";
    private static final String ATTR_CSRF = "jarquiz_csrf_token";
    private static final SecureRandom RANDOM = new SecureRandom();

    private SessionAuth() {
    }

    static void prepareUtf8(HttpServletRequest req, HttpServletResponse resp) {
        try {
            req.setCharacterEncoding("UTF-8");
        } catch (UnsupportedEncodingException ignored) {
        }
        resp.setCharacterEncoding("UTF-8");
    }

    static Long currentHostId(HttpServletRequest req) {
        HttpSession session = req.getSession(false);
        if (session == null) {
            return null;
        }
        Object id = session.getAttribute(ATTR_HOST_ID);
        return id instanceof Long l ? l : null;
    }

    static String currentHostName(HttpServletRequest req) {
        HttpSession session = req.getSession(false);
        if (session == null) {
            return null;
        }
        Object name = session.getAttribute(ATTR_HOST_NAME);
        return name instanceof String s ? s : null;
    }

    static Long requireHostId(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Long hostId = currentHostId(req);
        if (hostId == null) {
            resp.sendRedirect(req.getContextPath() + "/login");
            return null;
        }
        req.setAttribute("hostDisplayName", currentHostName(req));
        req.setAttribute("csrfToken", ensureCsrfToken(req));
        return hostId;
    }

    static void loginHost(HttpServletRequest req, HostAccount account) {
        HttpSession existing = req.getSession(false);
        if (existing != null) {
            existing.invalidate();
        }
        HttpSession fresh = req.getSession(true);
        fresh.setAttribute(ATTR_HOST_ID, account.id());
        fresh.setAttribute(ATTR_HOST_NAME, account.displayName());
        fresh.setAttribute(ATTR_CSRF, generateToken());
    }

    static void logoutHost(HttpServletRequest req) {
        HttpSession existing = req.getSession(false);
        if (existing != null) {
            existing.invalidate();
        }
    }

    static String ensureCsrfToken(HttpServletRequest req) {
        HttpSession session = req.getSession(true);
        Object existing = session.getAttribute(ATTR_CSRF);
        if (existing instanceof String token && !token.isEmpty()) {
            return token;
        }
        String fresh = generateToken();
        session.setAttribute(ATTR_CSRF, fresh);
        return fresh;
    }

    static boolean verifyCsrf(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        HttpSession session = req.getSession(false);
        String expected = session == null ? null : (String) session.getAttribute(ATTR_CSRF);
        String actual = req.getParameter("_csrf");
        if (actual == null || actual.isBlank()) {
            actual = req.getHeader("X-CSRF-Token");
        }
        if (expected == null || actual == null) {
            resp.sendError(HttpServletResponse.SC_FORBIDDEN, "Thiếu mã xác thực CSRF");
            return false;
        }
        boolean match = MessageDigest.isEqual(
            expected.getBytes(StandardCharsets.UTF_8),
            actual.getBytes(StandardCharsets.UTF_8)
        );
        if (!match) {
            resp.sendError(HttpServletResponse.SC_FORBIDDEN, "Mã xác thực CSRF không hợp lệ");
            return false;
        }
        return true;
    }

    static String playerCookieName(String pin) {
        return "jarquiz_player_" + pin;
    }

    static String readCookie(HttpServletRequest req, String name) {
        Cookie[] cookies = req.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (name.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }

    static void setHttpOnlyCookie(HttpServletResponse resp, String name, String value, int maxAgeSec) {
        String header = name + "=" + value + "; Path=/; HttpOnly; SameSite=Lax; Max-Age=" + maxAgeSec;
        resp.addHeader("Set-Cookie", header);
    }

    private static String generateToken() {
        byte[] bytes = new byte[24];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
