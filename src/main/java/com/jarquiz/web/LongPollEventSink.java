package com.jarquiz.web;

import com.jarquiz.live.EventSink;
import jakarta.servlet.AsyncContext;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;

final class LongPollEventSink implements EventSink {
    private final AsyncContext asyncContext;
    private final AtomicBoolean completed = new AtomicBoolean(false);

    LongPollEventSink(AsyncContext asyncContext) {
        this.asyncContext = asyncContext;
    }

    @Override
    public void send(String eventName, String jsonPayload) {
        send(eventName, -1L, jsonPayload);
    }

    @Override
    public void send(String eventName, long version, String jsonPayload) {
        if (!completed.compareAndSet(false, true)) {
            return;
        }
        String body = "kicked".equals(eventName)
            ? "{\"event\":\"kicked\",\"data\":" + jsonPayload + "}"
            : "{\"event\":\"" + eventName + "\",\"version\":" + version + ",\"state\":" + jsonPayload + "}";
        writeAndComplete(HttpServletResponse.SC_OK, body);
    }

    void completeUnchanged() {
        if (!completed.compareAndSet(false, true)) {
            return;
        }
        try {
            HttpServletResponse resp = (HttpServletResponse) asyncContext.getResponse();
            resp.setStatus(HttpServletResponse.SC_NO_CONTENT);
            resp.setHeader("Cache-Control", "no-cache, no-store, must-revalidate, no-transform");
            asyncContext.complete();
        } catch (IllegalStateException ignored) {
        }
    }

    void completeError(int status, String jsonBody) {
        if (!completed.compareAndSet(false, true)) {
            return;
        }
        writeAndComplete(status, jsonBody);
    }

    @Override
    public void close() {
        if (completed.compareAndSet(false, true)) {
            try {
                asyncContext.complete();
            } catch (IllegalStateException ignored) {
            }
        }
    }

    @Override
    public boolean isOpen() {
        return !completed.get();
    }

    private void writeAndComplete(int status, String jsonBody) {
        try {
            byte[] bytes = jsonBody.getBytes(StandardCharsets.UTF_8);
            HttpServletResponse resp = (HttpServletResponse) asyncContext.getResponse();
            resp.setStatus(status);
            resp.setContentType("application/json; charset=UTF-8");
            resp.setHeader("Cache-Control", "no-cache, no-store, must-revalidate, no-transform");
            resp.setHeader("Pragma", "no-cache");
            resp.setContentLength(bytes.length);
            resp.getOutputStream().write(bytes);
            resp.getOutputStream().flush();
        } catch (IOException | IllegalStateException ignored) {
        } finally {
            try {
                asyncContext.complete();
            } catch (IllegalStateException ignored) {
            }
        }
    }
}
