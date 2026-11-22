package com.jarquiz.quiz;

import com.jarquiz.quiz.QuizDraft.OptionDraft;
import com.jarquiz.quiz.QuizDraft.QuestionDraft;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

final class QuizSql {
    private QuizSql() {
    }

    static List<QuizSummary> listByHost(Connection conn, long hostId) throws SQLException {
        String sql = """
            SELECT q.id, q.title, q.description, q.updated_at, COUNT(qs.id) AS question_count
            FROM quizzes q
            LEFT JOIN questions qs ON qs.quiz_id = q.id
            WHERE q.host_id = ?
            GROUP BY q.id
            ORDER BY q.updated_at DESC, q.id DESC
            """;
        List<QuizSummary> list = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, hostId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(new QuizSummary(
                        rs.getLong("id"),
                        rs.getString("title"),
                        rs.getString("description"),
                        rs.getInt("question_count"),
                        Instant.ofEpochMilli(rs.getLong("updated_at"))
                    ));
                }
            }
        }
        return list;
    }

    static Optional<Quiz> findByIdForHost(Connection conn, long quizId, long hostId) throws SQLException {
        String quizSql = "SELECT id, host_id, title, description, created_at, updated_at FROM quizzes WHERE id = ? AND host_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(quizSql)) {
            ps.setLong(1, quizId);
            ps.setLong(2, hostId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                List<Question> questions = loadQuestions(conn, quizId);
                return Optional.of(new Quiz(
                    rs.getLong("id"),
                    rs.getLong("host_id"),
                    rs.getString("title"),
                    rs.getString("description"),
                    Instant.ofEpochMilli(rs.getLong("created_at")),
                    Instant.ofEpochMilli(rs.getLong("updated_at")),
                    questions
                ));
            }
        }
    }

    static Quiz save(Connection conn, long hostId, QuizDraft draft, Instant now) throws SQLException {
        long quizId;
        if (draft.id() == null) {
            quizId = insertQuiz(conn, hostId, draft.title(), draft.description(), now);
        } else {
            quizId = draft.id();
            int updated = updateQuizHeader(conn, quizId, hostId, draft.title(), draft.description(), now);
            if (updated == 0) {
                throw new QuizException("Không tìm thấy bộ câu hỏi hoặc bạn không có quyền chỉnh sửa");
            }
            deleteQuestionsForQuiz(conn, quizId);
        }
        insertQuestions(conn, quizId, draft.questions());
        return findByIdForHost(conn, quizId, hostId).orElseThrow();
    }

    static void delete(Connection conn, long quizId, long hostId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM quizzes WHERE id = ? AND host_id = ?")) {
            ps.setLong(1, quizId);
            ps.setLong(2, hostId);
            if (ps.executeUpdate() == 0) {
                throw new QuizException("Không tìm thấy bộ câu hỏi hoặc bạn không có quyền xóa");
            }
        }
    }

    private static long insertQuiz(Connection conn, long hostId, String title, String desc, Instant now) throws SQLException {
        String sql = "INSERT INTO quizzes(host_id, title, description, created_at, updated_at) VALUES (?, ?, ?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, hostId);
            ps.setString(2, title);
            ps.setString(3, desc);
            ps.setLong(4, now.toEpochMilli());
            ps.setLong(5, now.toEpochMilli());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return keys.getLong(1);
            }
        }
    }

    private static int updateQuizHeader(Connection conn, long quizId, long hostId, String title, String desc, Instant now) throws SQLException {
        String sql = "UPDATE quizzes SET title = ?, description = ?, updated_at = ? WHERE id = ? AND host_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, title);
            ps.setString(2, desc);
            ps.setLong(3, now.toEpochMilli());
            ps.setLong(4, quizId);
            ps.setLong(5, hostId);
            return ps.executeUpdate();
        }
    }

    private static void deleteQuestionsForQuiz(Connection conn, long quizId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM questions WHERE quiz_id = ?")) {
            ps.setLong(1, quizId);
            ps.executeUpdate();
        }
    }

    private static void insertQuestions(Connection conn, long quizId, List<QuestionDraft> questions) throws SQLException {
        String qSql = "INSERT INTO questions(quiz_id, position, question_type, prompt, time_limit_sec, base_points) VALUES (?, ?, ?, ?, ?, ?)";
        String oSql = "INSERT INTO question_options(question_id, position, label, is_correct) VALUES (?, ?, ?, ?)";
        try (PreparedStatement qPs = conn.prepareStatement(qSql, Statement.RETURN_GENERATED_KEYS);
             PreparedStatement oPs = conn.prepareStatement(oSql)) {
            for (int qi = 0; qi < questions.size(); qi++) {
                QuestionDraft q = questions.get(qi);
                qPs.setLong(1, quizId);
                qPs.setInt(2, qi);
                qPs.setString(3, q.type().name());
                qPs.setString(4, q.prompt());
                qPs.setInt(5, q.timeLimitSec());
                qPs.setInt(6, q.basePoints());
                qPs.executeUpdate();
                long questionId;
                try (ResultSet keys = qPs.getGeneratedKeys()) {
                    keys.next();
                    questionId = keys.getLong(1);
                }
                for (int oi = 0; oi < q.options().size(); oi++) {
                    OptionDraft opt = q.options().get(oi);
                    oPs.setLong(1, questionId);
                    oPs.setInt(2, oi);
                    oPs.setString(3, opt.label());
                    oPs.setInt(4, opt.correct() ? 1 : 0);
                    oPs.addBatch();
                }
                oPs.executeBatch();
            }
        }
    }

    private static List<Question> loadQuestions(Connection conn, long quizId) throws SQLException {
        String sql = "SELECT id, position, question_type, prompt, time_limit_sec, base_points FROM questions WHERE quiz_id = ? ORDER BY position ASC";
        List<Question> result = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, quizId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    long qId = rs.getLong("id");
                    result.add(new Question(
                        qId,
                        rs.getInt("position"),
                        QuestionType.valueOf(rs.getString("question_type")),
                        rs.getString("prompt"),
                        rs.getInt("time_limit_sec"),
                        rs.getInt("base_points"),
                        loadOptions(conn, qId)
                    ));
                }
            }
        }
        return result;
    }

    private static List<QuestionOption> loadOptions(Connection conn, long questionId) throws SQLException {
        String sql = "SELECT id, position, label, is_correct FROM question_options WHERE question_id = ? ORDER BY position ASC";
        List<QuestionOption> options = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, questionId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    options.add(new QuestionOption(
                        rs.getLong("id"),
                        rs.getInt("position"),
                        rs.getString("label"),
                        rs.getInt("is_correct") == 1
                    ));
                }
            }
        }
        return options;
    }
}
