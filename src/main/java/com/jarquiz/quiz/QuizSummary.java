package com.jarquiz.quiz;

import java.time.Instant;

public record QuizSummary(
    long id,
    String title,
    String description,
    int questionCount,
    Instant updatedAt
) {
}
