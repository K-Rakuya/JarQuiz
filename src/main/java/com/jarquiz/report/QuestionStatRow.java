package com.jarquiz.report;

public record QuestionStatRow(
    int questionIndex,
    String prompt,
    int totalAnswers,
    int correctAnswers,
    double accuracyPercent,
    long averageResponseMs
) {
}
