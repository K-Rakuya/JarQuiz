package com.jarquiz.quiz;

public record QuestionOption(
    long id,
    int position,
    String label,
    boolean correct
) {
}
