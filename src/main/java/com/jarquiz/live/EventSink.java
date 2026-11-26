package com.jarquiz.live;

public interface EventSink {
    void send(String eventName, String jsonPayload);

    void close();

    boolean isOpen();
}
