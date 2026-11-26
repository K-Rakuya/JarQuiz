package com.jarquiz.live;

import com.jarquiz.quiz.QuestionType;

import java.util.Comparator;
import java.util.Set;

final class ScoringCalculator {
    static final Comparator<RoomPlayer> RANK_COMPARATOR = Comparator
        .comparingInt((RoomPlayer p) -> p.score).reversed()
        .thenComparingLong(p -> p.correctResponseMs)
        .thenComparingInt(p -> p.joinedOrder);

    private ScoringCalculator() {
    }

    static boolean isCorrect(QuestionType type, Set<Integer> correctIndices, Set<Integer> selectedIndices) {
        if (selectedIndices.isEmpty()) {
            return false;
        }
        if (type == QuestionType.SINGLE_CHOICE || type == QuestionType.TRUE_FALSE) {
            return selectedIndices.size() == 1 && correctIndices.equals(selectedIndices);
        }
        return correctIndices.equals(selectedIndices);
    }

    static int calculatePoints(int basePoints, long timeLimitMs, long responseMs, int newStreak) {
        long clampedMs = Math.max(0L, Math.min(timeLimitMs, responseMs));
        long remainingMs = Math.max(0L, timeLimitMs - clampedMs);
        double speedFactor = 0.5 + 0.5 * ((double) remainingMs / timeLimitMs);
        long speedScore = Math.round(basePoints * speedFactor);
        int streakBonus = 100 * Math.min(Math.max(0, newStreak - 1), 5);
        return (int) speedScore + streakBonus;
    }
}
