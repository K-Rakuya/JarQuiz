package com.jarquiz.live;

public interface EventSink {
    void send(String eventName, String jsonPayload);

    default void send(String eventName, long version, String jsonPayload) {
        send(eventName, jsonPayload);
    }

    void close();

    boolean isOpen();
}
