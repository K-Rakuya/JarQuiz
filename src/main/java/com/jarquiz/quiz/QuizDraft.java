package com.jarquiz.quiz;

import java.util.List;

public record QuizDraft(
    Long id,
    String title,
    String description,
    List<QuestionDraft> questions
) {
    public QuizDraft {
        questions = questions == null ? List.of() : List.copyOf(questions);
    }

    public record QuestionDraft(
        QuestionType type,
        String prompt,
        int timeLimitSec,
        int basePoints,
        List<OptionDraft> options
    ) {
        public QuestionDraft {
            options = options == null ? List.of() : List.copyOf(options);
        }
    }

    public record OptionDraft(String label, boolean correct) {
    }
}
