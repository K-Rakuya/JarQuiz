package com.jarquiz.report;

public record CompletedAnswerData(
    int questionIndex,
    String questionPromptSnapshot,
    String playerNickname,
    String selectedOptionIndices,
    boolean correct,
    long responseMs,
    int pointsAwarded
) {
}
