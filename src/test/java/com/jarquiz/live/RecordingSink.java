package com.jarquiz.live;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

final class RecordingSink implements EventSink {
    record Event(String name, String payload) {
    }

    final List<Event> events = new CopyOnWriteArrayList<>();
    private final AtomicBoolean open = new AtomicBoolean(true);
    private final boolean failOnNextSend;

    RecordingSink() {
        this(false);
    }

    RecordingSink(boolean failOnNextSend) {
        this.failOnNextSend = failOnNextSend;
    }

    @Override
    public void send(String eventName, String jsonPayload) {
        if (failOnNextSend) {
            throw new RuntimeException("simulated network failure");
        }
        events.add(new Event(eventName, jsonPayload));
    }

    @Override
    public void close() {
        open.set(false);
    }

    @Override
    public boolean isOpen() {
        return open.get();
    }
}
