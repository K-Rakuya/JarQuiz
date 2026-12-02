package com.jarquiz.live;

import com.jarquiz.quiz.QuestionType;

import java.util.List;

public record HostRoomState(
    String pin,
    String quizTitle,
    RoomPhase phase,
    boolean locked,
    boolean paused,
    RoomSettings settings,
    int currentQuestionIndex,
    int totalQuestions,
    long serverNowMs,
    long phaseEndsAtMs,
    long phaseDurationMs,
    long pausedRemainingMs,
    int answeredCount,
    int activePlayerCount,
    HostQuestionView currentQuestion,
    List<LeaderboardEntry> players
) {
    public HostRoomState {
        players = List.copyOf(players);
    }

    public record HostQuestionView(
        int index,
        QuestionType type,
        String prompt,
        int timeLimitSec,
        int basePoints,
        List<String> optionLabels,
        List<Integer> correctOptionIndices,
        List<Integer> optionCounts
    ) {
        public HostQuestionView {
            optionLabels = List.copyOf(optionLabels);
            correctOptionIndices = List.copyOf(correctOptionIndices);
            optionCounts = List.copyOf(optionCounts);
        }
    }
}
