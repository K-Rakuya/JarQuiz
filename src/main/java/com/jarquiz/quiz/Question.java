package com.jarquiz.quiz;

import java.util.List;

public record Question(
    long id,
    int position,
    QuestionType type,
    String prompt,
    int timeLimitSec,
    int basePoints,
    List<QuestionOption> options
) {
    public Question {
        options = List.copyOf(options);
    }
}
