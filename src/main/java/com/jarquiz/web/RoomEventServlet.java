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
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

final class RoomEventServlet extends HttpServlet {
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
        if (pathInfo == null || !pathInfo.startsWith("/") || !pathInfo.endsWith("/events")) {
            resp.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        String pin = pathInfo.substring(1, pathInfo.length() - "/events".length()).trim();
        if (pin.isEmpty()) {
            resp.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }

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
        resp.setHeader("Cache-Control", "no-cache, no-store, must-revalidate");
        resp.setHeader("Connection", "keep-alive");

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
}
