package com.jarquiz.report;

import java.time.Instant;

public record SessionReportSummary(
    long sessionId,
    String quizTitle,
    String pinCode,
    int totalQuestions,
    int playerCount,
    Instant startedAt,
    Instant finishedAt
) {
}
