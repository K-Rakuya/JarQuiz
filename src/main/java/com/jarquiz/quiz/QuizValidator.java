package com.jarquiz.quiz;

import com.jarquiz.quiz.QuizDraft.OptionDraft;
import com.jarquiz.quiz.QuizDraft.QuestionDraft;

import java.util.ArrayList;
import java.util.List;

final class QuizValidator {
    static final int MAX_TITLE_LEN = 120;
    static final int MAX_DESCRIPTION_LEN = 500;
    static final int MAX_QUESTIONS = 100;
    static final int MAX_PROMPT_LEN = 500;
    static final int MAX_OPTION_LEN = 200;
    static final int MIN_TIME_SEC = 5;
    static final int MAX_TIME_SEC = 120;
    static final int MIN_POINTS = 100;
    static final int MAX_POINTS = 5000;

    private QuizValidator() {
    }

    static QuizDraft normalizeAndValidate(QuizDraft draft) {
        if (draft == null) {
            throw new QuizException("Dữ liệu bộ câu hỏi không hợp lệ");
        }
        String title = requireTrimmed(draft.title(), MAX_TITLE_LEN, "Tiêu đề bộ câu hỏi phải dài 1-" + MAX_TITLE_LEN + " ký tự");
        String description = draft.description() == null ? "" : draft.description().trim();
        if (description.length() > MAX_DESCRIPTION_LEN) {
            throw new QuizException("Mô tả bộ câu hỏi tối đa " + MAX_DESCRIPTION_LEN + " ký tự");
        }
        if (draft.questions().isEmpty() || draft.questions().size() > MAX_QUESTIONS) {
            throw new QuizException("Bộ câu hỏi phải có từ 1 đến " + MAX_QUESTIONS + " câu");
        }

        List<QuestionDraft> cleanQuestions = new ArrayList<>(draft.questions().size());
        for (int i = 0; i < draft.questions().size(); i++) {
            cleanQuestions.add(validateQuestion(i + 1, draft.questions().get(i)));
        }
        return new QuizDraft(draft.id(), title, description, cleanQuestions);
    }

    private static QuestionDraft validateQuestion(int number, QuestionDraft q) {
        if (q == null || q.type() == null) {
            throw new QuizException("Câu " + number + ": thiếu loại câu hỏi");
        }
        String prompt = requireTrimmed(q.prompt(), MAX_PROMPT_LEN, "Câu " + number + ": nội dung phải dài 1-" + MAX_PROMPT_LEN + " ký tự");
        if (q.timeLimitSec() < MIN_TIME_SEC || q.timeLimitSec() > MAX_TIME_SEC) {
            throw new QuizException("Câu " + number + ": thời gian phải từ " + MIN_TIME_SEC + " đến " + MAX_TIME_SEC + " giây");
        }
        if (q.basePoints() < MIN_POINTS || q.basePoints() > MAX_POINTS) {
            throw new QuizException("Câu " + number + ": điểm gốc phải từ " + MIN_POINTS + " đến " + MAX_POINTS);
        }

        List<OptionDraft> cleanOptions = new ArrayList<>();
        int correctCount = 0;
        for (OptionDraft opt : q.options()) {
            if (opt == null) {
                continue;
            }
            String label = opt.label() == null ? "" : opt.label().trim();
            if (label.isEmpty()) {
                throw new QuizException("Câu " + number + ": nội dung đáp án không được để trống");
            }
            if (label.length() > MAX_OPTION_LEN) {
                throw new QuizException("Câu " + number + ": đáp án tối đa " + MAX_OPTION_LEN + " ký tự");
            }
            if (opt.correct()) {
                correctCount++;
            }
            cleanOptions.add(new OptionDraft(label, opt.correct()));
        }

        validateOptionCounts(number, q.type(), cleanOptions.size(), correctCount);
        return new QuestionDraft(q.type(), prompt, q.timeLimitSec(), q.basePoints(), cleanOptions);
    }

    private static void validateOptionCounts(int number, QuestionType type, int optionCount, int correctCount) {
        switch (type) {
            case SINGLE_CHOICE -> {
                if (optionCount < 2 || optionCount > 4) {
                    throw new QuizException("Câu " + number + ": trắc nghiệm 1 đáp án cần 2-4 lựa chọn");
                }
                if (correctCount != 1) {
                    throw new QuizException("Câu " + number + ": trắc nghiệm 1 đáp án phải có đúng 1 đáp án đúng");
                }
            }
            case TRUE_FALSE -> {
                if (optionCount != 2) {
                    throw new QuizException("Câu " + number + ": câu Đúng/Sai phải có đúng 2 lựa chọn");
                }
                if (correctCount != 1) {
                    throw new QuizException("Câu " + number + ": câu Đúng/Sai phải có đúng 1 đáp án đúng");
                }
            }
            case MULTI_SELECT -> {
                if (optionCount < 2 || optionCount > 4) {
                    throw new QuizException("Câu " + number + ": câu chọn nhiều đáp án cần 2-4 lựa chọn");
                }
                if (correctCount < 1) {
                    throw new QuizException("Câu " + number + ": câu chọn nhiều đáp án phải có ít nhất 1 đáp án đúng");
                }
            }
        }
    }

    private static String requireTrimmed(String raw, int maxLen, String errorMessage) {
        if (raw == null) {
            throw new QuizException(errorMessage);
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty() || trimmed.length() > maxLen) {
            throw new QuizException(errorMessage);
        }
        return trimmed;
    }
}
