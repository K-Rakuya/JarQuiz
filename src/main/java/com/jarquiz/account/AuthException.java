package com.jarquiz.account;

public final class AuthException extends RuntimeException {
    public enum Code {
        INVALID_INPUT,
        USERNAME_TAKEN,
        INVALID_CREDENTIALS
    }

    private final Code code;

    public AuthException(Code code, String message) {
        super(message);
        this.code = code;
    }

    public Code code() {
        return code;
    }
}
