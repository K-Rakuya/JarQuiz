package com.jarquiz.live;

public final class LiveException extends RuntimeException {
    public enum Code {
        ROOM_NOT_FOUND,
        ROOM_LOCKED,
        ROOM_FULL,
        DUPLICATE_NICKNAME,
        INVALID_NICKNAME,
        UNAUTHORIZED,
        PLAYER_KICKED,
        ALREADY_SUBMITTED,
        QUESTION_CLOSED,
        INVALID_ANSWER,
        INVALID_STATE
    }

    private final Code code;

    public LiveException(Code code, String message) {
        super(message);
        this.code = code;
    }

    public Code code() {
        return code;
    }
}
