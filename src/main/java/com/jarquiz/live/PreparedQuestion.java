package com.jarquiz.live;

import com.jarquiz.quiz.Question;
import com.jarquiz.quiz.QuestionOption;
import com.jarquiz.quiz.QuestionType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

final class PreparedQuestion {
    final int index;
    final QuestionType type;
    final String prompt;
    final int timeLimitSec;
    final long timeLimitMs;
    final int basePoints;
    final List<String> optionLabels;
    final Set<Integer> correctIndices;
    final List<Integer> correctIndicesList;

    private PreparedQuestion(
        int index,
        QuestionType type,
        String prompt,
        int timeLimitSec,
        int basePoints,
        List<String> optionLabels,
        Set<Integer> correctIndices,
        List<Integer> correctIndicesList
    ) {
        this.index = index;
        this.type = type;
        this.prompt = prompt;
        this.timeLimitSec = timeLimitSec;
        this.timeLimitMs = timeLimitSec * 1000L;
        this.basePoints = basePoints;
        this.optionLabels = List.copyOf(optionLabels);
        this.correctIndices = Set.copyOf(correctIndices);
        this.correctIndicesList = List.copyOf(correctIndicesList);
    }

    static PreparedQuestion from(int index, Question source, boolean shuffleOptions, Random random) {
        List<QuestionOption> opts = new ArrayList<>(source.options());
        if (shuffleOptions && opts.size() > 1) {
            Collections.shuffle(opts, random);
        }
        List<String> labels = new ArrayList<>(opts.size());
        Set<Integer> correctSet = new LinkedHashSet<>();
        List<Integer> correctList = new ArrayList<>();
        for (int i = 0; i < opts.size(); i++) {
            QuestionOption opt = opts.get(i);
            labels.add(opt.label());
            if (opt.correct()) {
                correctSet.add(i);
                correctList.add(i);
            }
        }
        return new PreparedQuestion(
            index,
            source.type(),
            source.prompt(),
            source.timeLimitSec(),
            source.basePoints(),
            labels,
            correctSet,
            correctList
        );
    }
}
