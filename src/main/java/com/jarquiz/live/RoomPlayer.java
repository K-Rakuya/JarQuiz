package com.jarquiz.live;

final class RoomPlayer {
    final String id;
    final String token;
    final String nickname;
    final int joinedOrder;

    int score;
    int streak;
    int maxStreak;
    int correctCount;
    long correctResponseMs;
    int submittedQuestionIndex = -1;
    boolean lastCorrect;
    int lastPointsAwarded;
    boolean kicked;

    RoomPlayer(String id, String token, String nickname, int joinedOrder) {
        this.id = id;
        this.token = token;
        this.nickname = nickname;
        this.joinedOrder = joinedOrder;
    }
}
