package com.jarquiz.live;

public interface Subscription extends AutoCloseable {
    @Override
    void close();
}
