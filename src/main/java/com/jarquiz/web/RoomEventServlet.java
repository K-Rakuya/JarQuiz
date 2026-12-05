package com.jarquiz.web;

import com.jarquiz.live.LiveException;
import com.jarquiz.live.RoomHub;
import com.jarquiz.live.Subscription;
import jakarta.servlet.AsyncContext;
import jakarta.servlet.AsyncEvent;
import jakarta.servlet.AsyncListener;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

final class RoomEventServlet extends HttpServlet {
    private static final long LONG_POLL_TIMEOUT_MS = 20_000L;

    private final RoomHub roomHub;
    private final ScheduledExecutorService heartbeatPool;

    RoomEventServlet(RoomHub roomHub) {
        this.roomHub = roomHub;
        this.heartbeatPool = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread t = new Thread(runnable, "jarquiz-sse-heartbeat");
            t.setDaemon(true);
            return t;
        });
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        SessionAuth.prepareUtf8(req, resp);
        String pathInfo = req.getPathInfo();
        if (pathInfo == null || !pathInfo.startsWith("/")) {
            resp.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        if (pathInfo.endsWith("/state")) {
            String pin = extractPin(pathInfo, "/state");
            if (pin == null) {
                resp.sendError(HttpServletResponse.SC_NOT_FOUND);
                return;
            }
            handleLongPoll(req, resp, pin);
            return;
        }
        if (pathInfo.endsWith("/events")) {
            String pin = extractPin(pathInfo, "/events");
            if (pin == null) {
                resp.sendError(HttpServletResponse.SC_NOT_FOUND);
                return;
            }
            handleSse(req, resp, pin);
            return;
        }
        resp.sendError(HttpServletResponse.SC_NOT_FOUND);
    }

    private void handleLongPoll(HttpServletRequest req, HttpServletResponse resp, String pin) throws IOException {
        boolean asHost = "host".equalsIgnoreCase(req.getParameter("role"));
        Long hostId = SessionAuth.currentHostId(req);
        String playerToken = SessionAuth.readCookie(req, SessionAuth.playerCookieName(pin));

        if (asHost && hostId == null) {
            writeJson(resp, HttpServletResponse.SC_UNAUTHORIZED, "{\"error\":\"Phiên chủ phòng đã hết hạn\"}");
            return;
        }
        if (!asHost && (playerToken == null || playerToken.isBlank())) {
            writeJson(resp, HttpServletResponse.SC_UNAUTHORIZED, "{\"error\":\"Phiên người chơi không hợp lệ\"}");
            return;
        }

        long sinceVersion = parseLong(req.getParameter("since"), -1L);
        AsyncContext async = req.startAsync();
        async.setTimeout(LONG_POLL_TIMEOUT_MS);

        LongPollEventSink sink = new LongPollEventSink(async);
        AtomicReference<Subscription> subRef = new AtomicReference<>();
        Runnable cleanup = () -> {
            Subscription sub = subRef.getAndSet(null);
            if (sub != null) {
                sub.close();
            }
        };

        async.addListener(new AsyncListener() {
            @Override
            public void onComplete(AsyncEvent event) {
                cleanup.run();
            }

            @Override
            public void onTimeout(AsyncEvent event) {
                sink.completeUnchanged();
                cleanup.run();
            }

            @Override
            public void onError(AsyncEvent event) {
                cleanup.run();
            }

            @Override
            public void onStartAsync(AsyncEvent event) {
            }
        });

        try {
            Optional<Subscription> sub = asHost
                ? roomHub.awaitHostUpdate(pin, hostId, sinceVersion, sink)
                : roomHub.awaitPlayerUpdate(pin, playerToken, sinceVersion, sink);
            sub.ifPresent(subRef::set);
            if (!sink.isOpen()) {
                cleanup.run();
            }
        } catch (LiveException e) {
            int status = switch (e.code()) {
                case UNAUTHORIZED, PLAYER_KICKED -> HttpServletResponse.SC_FORBIDDEN;
                case ROOM_NOT_FOUND -> HttpServletResponse.SC_NOT_FOUND;
                default -> HttpServletResponse.SC_BAD_REQUEST;
            };
            String body = e.code() == LiveException.Code.PLAYER_KICKED
                ? "{\"event\":\"kicked\",\"message\":" + jsonString(e.getMessage()) + "}"
                : "{\"error\":" + jsonString(e.getMessage()) + "}";
            sink.completeError(status, body);
            cleanup.run();
        }
    }

    private void handleSse(HttpServletRequest req, HttpServletResponse resp, String pin) throws IOException {
        boolean asHost = "host".equalsIgnoreCase(req.getParameter("role"));
        Long hostId = SessionAuth.currentHostId(req);
        String playerToken = SessionAuth.readCookie(req, SessionAuth.playerCookieName(pin));

        if (asHost && hostId == null) {
            resp.sendError(HttpServletResponse.SC_UNAUTHORIZED);
            return;
        }
        if (!asHost && (playerToken == null || playerToken.isBlank())) {
            resp.sendError(HttpServletResponse.SC_UNAUTHORIZED);
            return;
        }

        resp.setContentType("text/event-stream; charset=UTF-8");
        resp.setHeader("Cache-Control", "no-cache, no-store, must-revalidate, no-transform");
        resp.setHeader("X-Accel-Buffering", "no");
        resp.flushBuffer();

        AsyncContext async = req.startAsync();
        async.setTimeout(0);

        SseEventSink sink = new SseEventSink(async);
        AtomicReference<Subscription> subRef = new AtomicReference<>();
        AtomicReference<ScheduledFuture<?>> pingRef = new AtomicReference<>();

        Runnable cleanup = () -> {
            ScheduledFuture<?> ping = pingRef.getAndSet(null);
            if (ping != null) {
                ping.cancel(false);
            }
            Subscription sub = subRef.getAndSet(null);
            if (sub != null) {
                sub.close();
            }
        };

        async.addListener(new AsyncListener() {
            @Override
            public void onComplete(AsyncEvent event) {
                cleanup.run();
            }

            @Override
            public void onTimeout(AsyncEvent event) {
                cleanup.run();
            }

            @Override
            public void onError(AsyncEvent event) {
                cleanup.run();
            }

            @Override
            public void onStartAsync(AsyncEvent event) {
            }
        });

        try {
            Subscription sub = asHost
                ? roomHub.subscribeHost(pin, hostId, sink)
                : roomHub.subscribePlayer(pin, playerToken, sink);
            subRef.set(sub);
            pingRef.set(heartbeatPool.scheduleAtFixedRate(() -> {
                if (!sink.sendHeartbeat()) {
                    cleanup.run();
                }
            }, 15, 15, TimeUnit.SECONDS));
        } catch (LiveException e) {
            cleanup.run();
            if (!resp.isCommitted()) {
                int status = switch (e.code()) {
                    case UNAUTHORIZED, PLAYER_KICKED -> HttpServletResponse.SC_FORBIDDEN;
                    case ROOM_NOT_FOUND -> HttpServletResponse.SC_NOT_FOUND;
                    default -> HttpServletResponse.SC_BAD_REQUEST;
                };
                resp.sendError(status, e.getMessage());
            }
        }
    }

    @Override
    public void destroy() {
        heartbeatPool.shutdownNow();
    }

    private static String extractPin(String pathInfo, String suffix) {
        if (pathInfo.length() <= suffix.length() + 1) {
            return null;
        }
        String pin = pathInfo.substring(1, pathInfo.length() - suffix.length()).trim();
        return pin.isEmpty() ? null : pin;
    }

    private static void writeJson(HttpServletResponse resp, int status, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        resp.setStatus(status);
        resp.setContentType("application/json; charset=UTF-8");
        resp.setHeader("Cache-Control", "no-cache, no-store, must-revalidate, no-transform");
        resp.setContentLength(bytes.length);
        resp.getOutputStream().write(bytes);
        resp.getOutputStream().flush();
    }

    private static String jsonString(String s) {
        if (s == null) {
            return "null";
        }
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    private static long parseLong(String raw, long fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            return Long.parseLong(raw.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
