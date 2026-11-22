package com.jarquiz.quiz;

import com.jarquiz.quiz.QuizDraft.OptionDraft;
import com.jarquiz.quiz.QuizDraft.QuestionDraft;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class SimpleJsonCodec {
    private static final int MAX_BYTES = 1_048_576;

    private SimpleJsonCodec() {
    }

    static QuizDraft parseQuizDraft(String jsonText) {
        if (jsonText == null || jsonText.isBlank()) {
            throw new QuizException("Nội dung JSON không được để trống");
        }
        if (jsonText.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            throw new QuizException("Tệp JSON vượt quá giới hạn 1 MB");
        }
        Parser parser = new Parser(jsonText);
        Object root = parser.parseRoot();
        Map<String, Object> obj = asObject(root, "JSON gốc phải là một đối tượng");

        String title = asString(obj.get("title"), "Thiếu tiêu đề bộ câu hỏi (title)");
        String description = obj.get("description") == null ? "" : asString(obj.get("description"), "Mô tả không hợp lệ");
        List<Object> rawQuestions = asArray(obj.get("questions"), "Thiếu danh sách câu hỏi (questions)");

        List<QuestionDraft> questions = new ArrayList<>(rawQuestions.size());
        for (int i = 0; i < rawQuestions.size(); i++) {
            Map<String, Object> qObj = asObject(rawQuestions.get(i), "Câu hỏi thứ " + (i + 1) + " không hợp lệ");
            questions.add(parseQuestion(i + 1, qObj));
        }
        return new QuizDraft(null, title, description, questions);
    }

    static String formatQuiz(Quiz quiz) {
        StringBuilder sb = new StringBuilder();
        sb.append("{\n");
        sb.append("  \"title\": ").append(quote(quiz.title())).append(",\n");
        sb.append("  \"description\": ").append(quote(quiz.description())).append(",\n");
        sb.append("  \"questions\": [\n");
        List<Question> questions = quiz.questions();
        for (int i = 0; i < questions.size(); i++) {
            Question q = questions.get(i);
            sb.append("    {\n");
            sb.append("      \"type\": ").append(quote(q.type().name())).append(",\n");
            sb.append("      \"prompt\": ").append(quote(q.prompt())).append(",\n");
            sb.append("      \"timeLimitSec\": ").append(q.timeLimitSec()).append(",\n");
            sb.append("      \"basePoints\": ").append(q.basePoints()).append(",\n");
            sb.append("      \"options\": [\n");
            List<QuestionOption> opts = q.options();
            for (int j = 0; j < opts.size(); j++) {
                QuestionOption opt = opts.get(j);
                sb.append("        { \"label\": ").append(quote(opt.label()))
                  .append(", \"correct\": ").append(opt.correct()).append(" }");
                if (j + 1 < opts.size()) {
                    sb.append(',');
                }
                sb.append('\n');
            }
            sb.append("      ]\n");
            sb.append("    }");
            if (i + 1 < questions.size()) {
                sb.append(',');
            }
            sb.append('\n');
        }
        sb.append("  ]\n}");
        return sb.toString();
    }

    private static QuestionDraft parseQuestion(int number, Map<String, Object> qObj) {
        String rawType = asString(qObj.get("type"), "Câu " + number + ": thiếu type");
        QuestionType type;
        try {
            type = QuestionType.valueOf(rawType.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new QuizException("Câu " + number + ": loại câu hỏi không hợp lệ (" + rawType + ")");
        }
        String prompt = asString(qObj.get("prompt"), "Câu " + number + ": thiếu prompt");
        int timeLimit = asInt(qObj.get("timeLimitSec"), "Câu " + number + ": timeLimitSec không hợp lệ");
        int basePoints = qObj.get("basePoints") == null
            ? 1000
            : asInt(qObj.get("basePoints"), "Câu " + number + ": basePoints không hợp lệ");

        List<Object> rawOpts = asArray(qObj.get("options"), "Câu " + number + ": thiếu options");
        List<OptionDraft> options = new ArrayList<>(rawOpts.size());
        for (Object rawOpt : rawOpts) {
            Map<String, Object> oObj = asObject(rawOpt, "Câu " + number + ": đáp án không hợp lệ");
            String label = asString(oObj.get("label"), "Câu " + number + ": thiếu label đáp án");
            boolean correct = asBoolean(oObj.get("correct"), "Câu " + number + ": thiếu trường correct");
            options.add(new OptionDraft(label, correct));
        }
        return new QuestionDraft(type, prompt, timeLimit, basePoints, options);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asObject(Object value, String message) {
        if (value instanceof Map<?, ?> map) {
            return (Map<String, Object>) map;
        }
        throw new QuizException(message);
    }

    @SuppressWarnings("unchecked")
    private static List<Object> asArray(Object value, String message) {
        if (value instanceof List<?> list) {
            return (List<Object>) list;
        }
        throw new QuizException(message);
    }

    private static String asString(Object value, String message) {
        if (value instanceof String s) {
            return s;
        }
        throw new QuizException(message);
    }

    private static int asInt(Object value, String message) {
        if (value instanceof Number n) {
            return n.intValue();
        }
        throw new QuizException(message);
    }

    private static boolean asBoolean(Object value, String message) {
        if (value instanceof Boolean b) {
            return b;
        }
        throw new QuizException(message);
    }

    private static String quote(String s) {
        StringBuilder sb = new StringBuilder(s.length() + 4);
        sb.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        sb.append('"');
        return sb.toString();
    }

    private static final class Parser {
        private final String src;
        private int pos;

        Parser(String src) {
            this.src = src;
        }

        Object parseRoot() {
            skipWs();
            Object val = parseValue();
            skipWs();
            if (pos < src.length()) {
                throw new QuizException("JSON dư ký tự không hợp lệ ở vị trí " + pos);
            }
            return val;
        }

        private Object parseValue() {
            skipWs();
            if (pos >= src.length()) {
                throw new QuizException("JSON kết thúc đột ngột");
            }
            char c = src.charAt(pos);
            return switch (c) {
                case '{' -> parseObject();
                case '[' -> parseArray();
                case '"' -> parseString();
                case 't', 'f' -> parseBoolean();
                case 'n' -> parseNull();
                default -> {
                    if (c == '-' || (c >= '0' && c <= '9')) {
                        yield parseNumber();
                    }
                    throw new QuizException("Ký tự JSON không hợp lệ tại vị trí " + pos);
                }
            };
        }

        private Map<String, Object> parseObject() {
            pos++;
            Map<String, Object> map = new LinkedHashMap<>();
            skipWs();
            if (peek('}')) {
                pos++;
                return map;
            }
            while (true) {
                skipWs();
                if (!peek('"')) {
                    throw new QuizException("Thiếu tên trường chuỗi trong JSON tại vị trí " + pos);
                }
                String key = parseString();
                skipWs();
                expect(':');
                Object value = parseValue();
                map.put(key, value);
                skipWs();
                if (peek('}')) {
                    pos++;
                    return map;
                }
                expect(',');
            }
        }

        private List<Object> parseArray() {
            pos++;
            List<Object> list = new ArrayList<>();
            skipWs();
            if (peek(']')) {
                pos++;
                return list;
            }
            while (true) {
                list.add(parseValue());
                skipWs();
                if (peek(']')) {
                    pos++;
                    return list;
                }
                expect(',');
            }
        }

        private String parseString() {
            expect('"');
            StringBuilder sb = new StringBuilder();
            while (pos < src.length()) {
                char c = src.charAt(pos++);
                if (c == '"') {
                    return sb.toString();
                }
                if (c == '\\') {
                    if (pos >= src.length()) {
                        throw new QuizException("Chuỗi escape JSON chưa đóng");
                    }
                    char esc = src.charAt(pos++);
                    switch (esc) {
                        case '"', '\\', '/' -> sb.append(esc);
                        case 'b' -> sb.append('\b');
                        case 'f' -> sb.append('\f');
                        case 'n' -> sb.append('\n');
                        case 'r' -> sb.append('\r');
                        case 't' -> sb.append('\t');
                        case 'u' -> sb.append(parseUnicodeEscape());
                        default -> throw new QuizException("Escape JSON không hợp lệ: \\" + esc);
                    }
                } else {
                    sb.append(c);
                }
            }
            throw new QuizException("Chuỗi JSON chưa đóng dấu ngoặc kép");
        }

        private char parseUnicodeEscape() {
            if (pos + 4 > src.length()) {
                throw new QuizException("Mã unicode \\uXXXX trong JSON không đầy đủ");
            }
            String hex = src.substring(pos, pos + 4);
            pos += 4;
            try {
                return (char) Integer.parseInt(hex, 16);
            } catch (NumberFormatException e) {
                throw new QuizException("Mã unicode \\u" + hex + " không hợp lệ");
            }
        }

        private Boolean parseBoolean() {
            if (src.startsWith("true", pos)) {
                pos += 4;
                return Boolean.TRUE;
            }
            if (src.startsWith("false", pos)) {
                pos += 5;
                return Boolean.FALSE;
            }
            throw new QuizException("Giá trị boolean JSON không hợp lệ tại vị trí " + pos);
        }

        private Object parseNull() {
            if (src.startsWith("null", pos)) {
                pos += 4;
                return null;
            }
            throw new QuizException("Giá trị null JSON không hợp lệ tại vị trí " + pos);
        }

        private Number parseNumber() {
            int start = pos;
            if (src.charAt(pos) == '-') {
                pos++;
            }
            boolean isDouble = false;
            while (pos < src.length()) {
                char c = src.charAt(pos);
                if (c >= '0' && c <= '9') {
                    pos++;
                } else if (c == '.' || c == 'e' || c == 'E' || c == '+' || c == '-') {
                    if (c == '-' || c == '+') {
                        if (pos == start || (src.charAt(pos - 1) != 'e' && src.charAt(pos - 1) != 'E')) {
                            break;
                        }
                    } else {
                        isDouble = true;
                    }
                    pos++;
                } else {
                    break;
                }
            }
            String numStr = src.substring(start, pos);
            try {
                return isDouble ? Double.parseDouble(numStr) : Long.parseLong(numStr);
            } catch (NumberFormatException e) {
                throw new QuizException("Số JSON không hợp lệ: " + numStr);
            }
        }

        private void skipWs() {
            while (pos < src.length() && Character.isWhitespace(src.charAt(pos))) {
                pos++;
            }
        }

        private boolean peek(char expected) {
            return pos < src.length() && src.charAt(pos) == expected;
        }

        private void expect(char expected) {
            if (pos >= src.length() || src.charAt(pos) != expected) {
                throw new QuizException("Kỳ vọng '" + expected + "' trong JSON tại vị trí " + pos);
            }
            pos++;
        }
    }
}
