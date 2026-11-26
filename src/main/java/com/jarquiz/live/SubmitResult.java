package com.jarquiz.live;

public record SubmitResult(
    boolean accepted,
    boolean revealed,
    int answeredCount,
    int activePlayerCount
) {
}
