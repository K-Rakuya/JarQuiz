package com.jarquiz.report;

import java.time.Instant;
import java.util.List;

public record CompletedRoomData(
    Long quizId,
    long hostId,
    String quizTitleSnapshot,
    String pinCode,
    int totalQuestions,
    Instant startedAt,
    Instant finishedAt,
    List<CompletedPlayerData> players,
    List<CompletedAnswerData> answers
) {
    public CompletedRoomData {
        players = List.copyOf(players);
        answers = List.copyOf(answers);
    }
}
