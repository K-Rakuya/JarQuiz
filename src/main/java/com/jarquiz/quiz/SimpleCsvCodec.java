package com.jarquiz.quiz;

import com.jarquiz.quiz.QuizDraft.OptionDraft;
import com.jarquiz.quiz.QuizDraft.QuestionDraft;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

final class SimpleCsvCodec {
    private static final String UTF8_BOM = "\uFEFF";
    private static final int MAX_BYTES = 1_048_576;
    private static final String HEADER =
        "question_type,prompt,time_limit_sec,base_points,option_1,option_2,option_3,option_4,correct_indices";

    private SimpleCsvCodec() {
    }

    static QuizDraft parseQuizDraft(String title, String description, String csvText) {
        if (csvText == null || csvText.isBlank()) {
            throw new QuizException("Nội dung CSV không được để trống");
        }
        if (csvText.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            throw new QuizException("Tệp CSV vượt quá giới hạn 1 MB");
        }
        String clean = csvText.startsWith(UTF8_BOM) ? csvText.substring(1) : csvText;
        List<List<String>> rows = parseRows(clean);
        if (rows.isEmpty()) {
            throw new QuizException("Tệp CSV không có dữ liệu");
        }

        int startRow = 0;
        if (!rows.get(0).isEmpty() && "question_type".equalsIgnoreCase(rows.get(0).get(0).trim())) {
            startRow = 1;
        }

        List<QuestionDraft> questions = new ArrayList<>();
        for (int r = startRow; r < rows.size(); r++) {
            List<String> row = rows.get(r);
            if (row.size() == 1 && row.get(0).isBlank()) {
                continue;
            }
            questions.add(parseQuestionRow(r + 1, row));
        }
        return new QuizDraft(null, title, description, questions);
    }

    static String formatQuiz(Quiz quiz) {
        StringBuilder sb = new StringBuilder(UTF8_BOM);
        sb.append(HEADER).append('\n');
        for (Question q : quiz.questions()) {
            sb.append(q.type().name()).append(',')
              .append(csvCell(q.prompt())).append(',')
              .append(q.timeLimitSec()).append(',')
              .append(q.basePoints());

            List<QuestionOption> opts = q.options();
            StringBuilder correctIndices = new StringBuilder();
            for (int i = 0; i < 4; i++) {
                sb.append(',');
                if (i < opts.size()) {
                    QuestionOption opt = opts.get(i);
                    sb.append(csvCell(opt.label()));
                    if (opt.correct()) {
                        if (!correctIndices.isEmpty()) {
                            correctIndices.append(';');
                        }
                        correctIndices.append(i + 1);
                    }
                }
            }
            sb.append(',').append(csvCell(correctIndices.toString())).append('\n');
        }
        return sb.toString();
    }

    private static QuestionDraft parseQuestionRow(int rowNum, List<String> row) {
        if (row.size() != 9) {
            throw new QuizException("Dòng CSV " + rowNum + ": cần đúng 9 cột theo mẫu chuẩn");
        }
        QuestionType type;
        try {
            type = QuestionType.valueOf(row.get(0).trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new QuizException("Dòng CSV " + rowNum + ": question_type không hợp lệ");
        }
        String prompt = row.get(1);
        int timeLimit = parseIntCell(rowNum, row.get(2), "time_limit_sec");
        int basePoints = row.get(3).trim().isEmpty() ? 1000 : parseIntCell(rowNum, row.get(3), "base_points");

        List<String> labels = new ArrayList<>();
        for (int col = 4; col <= 7; col++) {
            String cell = row.get(col).trim();
            if (!cell.isEmpty()) {
                labels.add(cell);
            }
        }
        Set<Integer> correctPositions = parseCorrectIndices(rowNum, row.get(8), labels.size());
        List<OptionDraft> options = new ArrayList<>(labels.size());
        for (int i = 0; i < labels.size(); i++) {
            options.add(new OptionDraft(labels.get(i), correctPositions.contains(i + 1)));
        }
        return new QuestionDraft(type, prompt, timeLimit, basePoints, options);
    }

    private static int parseIntCell(int rowNum, String raw, String field) {
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            throw new QuizException("Dòng CSV " + rowNum + ": " + field + " phải là số nguyên");
        }
    }

    private static Set<Integer> parseCorrectIndices(int rowNum, String raw, int optionCount) {
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            throw new QuizException("Dòng CSV " + rowNum + ": thiếu correct_indices");
        }
        Set<Integer> set = new HashSet<>();
        for (String part : trimmed.split(";")) {
            int idx = parseIntCell(rowNum, part, "correct_indices");
            if (idx < 1 || idx > optionCount) {
                throw new QuizException("Dòng CSV " + rowNum + ": chỉ số đáp án đúng " + idx + " vượt quá số đáp án");
            }
            set.add(idx);
        }
        return set;
    }

    private static List<List<String>> parseRows(String input) {
        List<List<String>> rows = new ArrayList<>();
        List<String> currentRow = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean inQuotes = false;

        int i = 0;
        while (i < input.length()) {
            char c = input.charAt(i);
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < input.length() && input.charAt(i + 1) == '"') {
                        cell.append('"');
                        i += 2;
                        continue;
                    }
                    inQuotes = false;
                } else {
                    cell.append(c);
                }
            } else {
                if (c == '"') {
                    if (!cell.isEmpty()) {
                        throw new QuizException("Dấu ngoặc kép CSV đặt sai vị trí");
                    }
                    inQuotes = true;
                } else if (c == ',') {
                    currentRow.add(cell.toString());
                    cell.setLength(0);
                } else if (c == '\r' || c == '\n') {
                    if (c == '\r' && i + 1 < input.length() && input.charAt(i + 1) == '\n') {
                        i++;
                    }
                    currentRow.add(cell.toString());
                    cell.setLength(0);
                    rows.add(currentRow);
                    currentRow = new ArrayList<>();
                } else {
                    cell.append(c);
                }
            }
            i++;
        }

        if (inQuotes) {
            throw new QuizException("Ô dữ liệu CSV chưa đóng dấu ngoặc kép");
        }
        if (!cell.isEmpty() || !currentRow.isEmpty()) {
            currentRow.add(cell.toString());
            rows.add(currentRow);
        }
        return rows;
    }

    private static String csvCell(String value) {
        if (value == null) {
            return "";
        }
        boolean needsQuotes = value.indexOf(',') >= 0 || value.indexOf('"') >= 0
            || value.indexOf('\n') >= 0 || value.indexOf('\r') >= 0;
        if (!needsQuotes) {
            return value;
        }
        return '"' + value.replace("\"", "\"\"") + '"';
    }
}
