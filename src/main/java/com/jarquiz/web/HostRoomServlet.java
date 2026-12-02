package com.jarquiz.web;

import com.jarquiz.live.HostRoomState;
import com.jarquiz.live.LiveException;
import com.jarquiz.live.RoomCreated;
import com.jarquiz.live.RoomHub;
import com.jarquiz.live.RoomSettings;
import com.jarquiz.quiz.Quiz;
import com.jarquiz.quiz.QuizLibrary;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.util.Optional;

final class HostRoomServlet extends HttpServlet {
    private final QuizLibrary quizLibrary;
    private final RoomHub roomHub;

    HostRoomServlet(QuizLibrary quizLibrary, RoomHub roomHub) {
        this.quizLibrary = quizLibrary;
        this.roomHub = roomHub;
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        SessionAuth.prepareUtf8(req, resp);
        Long hostId = SessionAuth.requireHostId(req, resp);
        if (hostId == null) {
            return;
        }
        String pathInfo = req.getPathInfo();
        if (pathInfo == null || pathInfo.length() < 2) {
            resp.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        String pin = pathInfo.substring(1);
        try {
            Optional<HostRoomState> state = roomHub.getHostState(pin, hostId);
            if (state.isEmpty()) {
                resp.sendError(HttpServletResponse.SC_NOT_FOUND);
                return;
            }
            req.setAttribute("pin", pin);
            req.setAttribute("roomState", state.get());
            req.getRequestDispatcher("/WEB-INF/views/host-room.jsp").forward(req, resp);
        } catch (LiveException e) {
            resp.sendError(HttpServletResponse.SC_FORBIDDEN, e.getMessage());
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        SessionAuth.prepareUtf8(req, resp);
        Long hostId = SessionAuth.requireHostId(req, resp);
        if (hostId == null || !SessionAuth.verifyCsrf(req, resp)) {
            return;
        }

        String pathInfo = req.getPathInfo();
        if ("/create".equals(pathInfo)) {
            handleCreate(req, resp, hostId);
            return;
        }

        if (pathInfo == null || !pathInfo.startsWith("/")) {
            resp.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        String[] parts = pathInfo.substring(1).split("/");
        if (parts.length != 2) {
            resp.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }

        String pin = parts[0];
        String action = parts[1];
        boolean wantsJson = wantsJson(req);

        try {
            switch (action) {
                case "start" -> roomHub.startGame(pin, hostId);
                case "reveal" -> roomHub.revealNow(pin, hostId);
                case "next" -> roomHub.nextStep(pin, hostId);
                case "pause" -> roomHub.pauseRoom(pin, hostId);
                case "resume" -> roomHub.resumeRoom(pin, hostId);
                case "lock" -> roomHub.setLocked(pin, hostId, "true".equalsIgnoreCase(req.getParameter("locked")));
                case "kick" -> roomHub.kickPlayer(pin, hostId, req.getParameter("playerId"));
                case "end" -> roomHub.endRoomEarly(pin, hostId);
                default -> {
                    resp.sendError(HttpServletResponse.SC_NOT_FOUND);
                    return;
                }
            }
            if (wantsJson) {
                writeJson(resp, HttpServletResponse.SC_OK, "{\"ok\":true}");
            } else {
                resp.sendRedirect(req.getContextPath() + "/host/rooms/" + pin);
            }
        } catch (LiveException e) {
            int status = switch (e.code()) {
                case UNAUTHORIZED -> HttpServletResponse.SC_FORBIDDEN;
                case ROOM_NOT_FOUND -> HttpServletResponse.SC_NOT_FOUND;
                default -> HttpServletResponse.SC_BAD_REQUEST;
            };
            if (wantsJson) {
                writeJson(resp, status, "{\"error\":" + jsonString(e.getMessage()) + "}");
            } else {
                resp.sendError(status, e.getMessage());
            }
        }
    }

    private void handleCreate(HttpServletRequest req, HttpServletResponse resp, long hostId) throws IOException {
        long quizId = parseLong(req.getParameter("quizId"));
        Optional<Quiz> quiz = quizId > 0 ? quizLibrary.findByIdForHost(quizId, hostId) : Optional.empty();
        if (quiz.isEmpty()) {
            resp.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        boolean shuffleQuestions = "true".equalsIgnoreCase(req.getParameter("shuffleQuestions"))
            || "on".equalsIgnoreCase(req.getParameter("shuffleQuestions"));
        boolean shuffleOptions = "true".equalsIgnoreCase(req.getParameter("shuffleOptions"))
            || "on".equalsIgnoreCase(req.getParameter("shuffleOptions"));
        boolean allowLateJoin = "true".equalsIgnoreCase(req.getParameter("allowLateJoin"))
            || "on".equalsIgnoreCase(req.getParameter("allowLateJoin"));
        int maxPlayers = parseInt(req.getParameter("maxPlayers"), 50);
        int revealDurationSec = parseInt(req.getParameter("revealDurationSec"), 4);

        try {
            RoomSettings settings = new RoomSettings(shuffleQuestions, shuffleOptions, maxPlayers, allowLateJoin, revealDurationSec);
            RoomCreated created = roomHub.createRoom(hostId, quiz.get(), settings);
            resp.sendRedirect(req.getContextPath() + "/host/rooms/" + created.pin());
        } catch (LiveException e) {
            resp.sendRedirect(req.getContextPath() + "/host/dashboard?error=room");
        }
    }

    private static boolean wantsJson(HttpServletRequest req) {
        String accept = req.getHeader("Accept");
        return accept != null && accept.contains("application/json");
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

    private static long parseLong(String raw) {
        if (raw == null || raw.isBlank()) {
            return -1;
        }
        try {
            return Long.parseLong(raw.trim());
        } catch (NumberFormatException e) {
            return -1;
        }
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
