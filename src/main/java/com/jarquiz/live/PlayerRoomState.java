package com.jarquiz.live;

import com.jarquiz.quiz.QuestionType;

import java.util.List;

public record PlayerRoomState(
    String pin,
    String quizTitle,
    RoomPhase phase,
    boolean paused,
    String playerId,
    String nickname,
    int score,
    int streak,
    int rank,
    int totalPlayers,
    int currentQuestionIndex,
    int totalQuestions,
    long serverNowMs,
    long phaseEndsAtMs,
    long phaseDurationMs,
    long pausedRemainingMs,
    boolean alreadySubmitted,
    boolean lastCorrect,
    int lastPointsAwarded,
    PlayerQuestionView currentQuestion,
    List<LeaderboardEntry> topLeaderboard
) {
    public PlayerRoomState {
        topLeaderboard = List.copyOf(topLeaderboard);
    }

    public record PlayerQuestionView(
        int index,
        QuestionType type,
        String prompt,
        int timeLimitSec,
        int basePoints,
        List<String> optionLabels,
        List<Integer> correctOptionIndices,
        List<Integer> selectedIndices
    ) {
        public PlayerQuestionView {
            optionLabels = List.copyOf(optionLabels);
            correctOptionIndices = List.copyOf(correctOptionIndices);
            selectedIndices = List.copyOf(selectedIndices);
        }
    }
}
