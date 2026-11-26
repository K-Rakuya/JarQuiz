package com.jarquiz.live;

public record LeaderboardEntry(
    int rank,
    String playerId,
    String nickname,
    int score,
    int streak,
    int correctCount,
    long correctResponseMs
) {
}
