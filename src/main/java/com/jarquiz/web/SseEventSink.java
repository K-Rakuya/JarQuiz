package com.jarquiz.web;

import com.jarquiz.live.EventSink;
import jakarta.servlet.AsyncContext;

import java.io.IOException;
import java.io.PrintWriter;
import java.util.concurrent.atomic.AtomicBoolean;

final class SseEventSink implements EventSink {
    private final AsyncContext asyncContext;
    private final PrintWriter writer;
    private final AtomicBoolean open = new AtomicBoolean(true);

    SseEventSink(AsyncContext asyncContext) throws IOException {
        this.asyncContext = asyncContext;
        this.writer = asyncContext.getResponse().getWriter();
    }

    @Override
    public synchronized void send(String eventName, String jsonPayload) {
        if (!open.get()) {
            throw new IllegalStateException("SSE sink closed");
        }
        writer.write("event: ");
        writer.write(eventName);
        writer.write("\ndata: ");
        writer.write(jsonPayload);
        writer.write("\n\n");
        writer.flush();
        if (writer.checkError()) {
            open.set(false);
            throw new IllegalStateException("SSE client disconnected");
        }
    }

    synchronized boolean sendHeartbeat() {
        if (!open.get()) {
            return false;
        }
        writer.write(": ping\n\n");
        writer.flush();
        if (writer.checkError()) {
            open.set(false);
            return false;
        }
        return true;
    }

    @Override
    public synchronized void close() {
        if (open.compareAndSet(true, false)) {
            try {
                asyncContext.complete();
            } catch (IllegalStateException ignored) {
            }
        }
    }

    @Override
    public boolean isOpen() {
        return open.get();
    }
}
