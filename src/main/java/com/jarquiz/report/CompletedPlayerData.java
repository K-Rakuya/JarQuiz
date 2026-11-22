package com.jarquiz.report;

public record CompletedPlayerData(
    String nickname,
    int finalRank,
    int totalScore,
    int correctCount,
    long correctResponseMs,
    int maxStreak
) {
}
