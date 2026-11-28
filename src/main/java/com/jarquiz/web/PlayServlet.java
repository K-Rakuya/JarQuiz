package com.jarquiz.web;

import com.jarquiz.live.JoinResult;
import com.jarquiz.live.LiveException;
import com.jarquiz.live.PlayerRoomState;
import com.jarquiz.live.RoomHub;
import com.jarquiz.live.SubmitResult;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

final class PlayServlet extends HttpServlet {
    private final RoomHub roomHub;

    PlayServlet(RoomHub roomHub) {
        this.roomHub = roomHub;
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        SessionAuth.prepareUtf8(req, resp);
        String servletPath = req.getServletPath();
        String pathInfo = req.getPathInfo();

        if ("/play".equals(servletPath) && (pathInfo == null || "/".equals(pathInfo))) {
            req.getRequestDispatcher("/WEB-INF/views/home.jsp").forward(req, resp);
            return;
        }

        if ("/play".equals(servletPath) && pathInfo != null && pathInfo.length() > 1) {
            String pin = pathInfo.substring(1).trim();
            String token = SessionAuth.readCookie(req, SessionAuth.playerCookieName(pin));
            Optional<PlayerRoomState> state = roomHub.reconnect(pin, token);
            if (state.isEmpty()) {
                req.setAttribute("error", "Phiên tham gia phòng " + pin + " không còn hiệu lực. Vui lòng nhập lại mã PIN.");
                req.setAttribute("pin", pin);
                req.getRequestDispatcher("/WEB-INF/views/home.jsp").forward(req, resp);
                return;
            }
            req.setAttribute("pin", pin);
            req.setAttribute("playerState", state.get());
            req.getRequestDispatcher("/WEB-INF/views/player-room.jsp").forward(req, resp);
            return;
        }

        resp.sendError(HttpServletResponse.SC_NOT_FOUND);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        SessionAuth.prepareUtf8(req, resp);
        String servletPath = req.getServletPath();
        String pathInfo = req.getPathInfo();

        if ("/play".equals(servletPath) && "/join".equals(pathInfo)) {
            handleJoin(req, resp);
            return;
        }

        if ("/api/play".equals(servletPath) && pathInfo != null && pathInfo.endsWith("/answer")) {
            String pin = pathInfo.substring(1, pathInfo.length() - "/answer".length()).trim();
            handleAnswer(req, resp, pin);
            return;
        }

        resp.sendError(HttpServletResponse.SC_NOT_FOUND);
    }

    private void handleJoin(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        String pin = req.getParameter("pin") == null ? "" : req.getParameter("pin").trim();
        String nickname = req.getParameter("nickname") == null ? "" : req.getParameter("nickname").trim();
        try {
            JoinResult result = roomHub.join(pin, nickname);
            SessionAuth.setHttpOnlyCookie(resp, SessionAuth.playerCookieName(pin), result.playerToken(), 86_400);
            resp.sendRedirect(req.getContextPath() + "/play/" + pin);
        } catch (LiveException e) {
            req.setAttribute("error", e.getMessage());
            req.setAttribute("pin", pin);
            req.setAttribute("nickname", nickname);
            req.getRequestDispatcher("/WEB-INF/views/home.jsp").forward(req, resp);
        }
    }

    private void handleAnswer(HttpServletRequest req, HttpServletResponse resp, String pin) throws IOException {
        String token = SessionAuth.readCookie(req, SessionAuth.playerCookieName(pin));
        int questionIndex = parseInt(req.getParameter("questionIndex"), -1);
        List<Integer> selected = parseSelectedIndices(req.getParameterValues("selected"));
        try {
            SubmitResult result = roomHub.submitAnswer(pin, token, questionIndex, selected);
            writeJson(
                resp,
                HttpServletResponse.SC_OK,
                "{\"accepted\":" + result.accepted()
                    + ",\"revealed\":" + result.revealed()
                    + ",\"answeredCount\":" + result.answeredCount()
                    + ",\"activePlayerCount\":" + result.activePlayerCount() + "}"
            );
        } catch (LiveException e) {
            int status = switch (e.code()) {
                case UNAUTHORIZED, PLAYER_KICKED -> HttpServletResponse.SC_FORBIDDEN;
                case ROOM_NOT_FOUND -> HttpServletResponse.SC_NOT_FOUND;
                case ALREADY_SUBMITTED, QUESTION_CLOSED -> HttpServletResponse.SC_CONFLICT;
                default -> HttpServletResponse.SC_BAD_REQUEST;
            };
            writeJson(resp, status, "{\"error\":" + jsonString(e.getMessage()) + "}");
        }
    }

    private static List<Integer> parseSelectedIndices(String[] values) {
        List<Integer> list = new ArrayList<>();
        if (values == null) {
            return list;
        }
        for (String val : values) {
            if (val == null || val.isBlank()) {
                continue;
            }
            for (String part : val.split(",")) {
                int parsed = parseInt(part, -1);
                if (parsed >= 0) {
                    list.add(parsed);
                }
            }
        }
        return list;
    }

    private static void writeJson(HttpServletResponse resp, int status, String json) throws IOException {
        resp.setStatus(status);
        resp.setContentType("application/json; charset=UTF-8");
        resp.getWriter().write(json);
    }

    private static String jsonString(String s) {
        if (s == null) {
            return "null";
        }
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    private static int parseInt(String raw, int fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
