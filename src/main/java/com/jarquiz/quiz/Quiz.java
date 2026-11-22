package com.jarquiz.quiz;

import java.time.Instant;
import java.util.List;

public record Quiz(
    long id,
    long hostId,
    String title,
    String description,
    Instant createdAt,
    Instant updatedAt,
    List<Question> questions
) {
    public Quiz {
        questions = List.copyOf(questions);
    }
}
