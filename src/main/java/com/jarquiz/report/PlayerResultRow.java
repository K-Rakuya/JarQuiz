package com.jarquiz.report;

public record PlayerResultRow(
    int finalRank,
    String nickname,
    int totalScore,
    int correctCount,
    long correctResponseMs,
    int maxStreak
) {
}
