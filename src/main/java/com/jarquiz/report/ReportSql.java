package com.jarquiz.report;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

final class ReportSql {
    private ReportSql() {
    }

    static long insertCompletedRoom(Connection conn, CompletedRoomData data) throws SQLException {
        long sessionId = insertSession(conn, data);
        insertPlayers(conn, sessionId, data.players());
        insertAnswers(conn, sessionId, data.answers());
        return sessionId;
    }

    static List<SessionReportSummary> listByHost(Connection conn, long hostId) throws SQLException {
        String sql = """
            SELECT id, quiz_title_snapshot, pin_code, total_questions, player_count, started_at, finished_at
            FROM game_sessions
            WHERE host_id = ?
            ORDER BY finished_at DESC, id DESC
            """;
        List<SessionReportSummary> list = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, hostId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapSummary(rs));
                }
            }
        }
        return list;
    }

    static Optional<SessionReportSummary> findSummaryForHost(Connection conn, long sessionId, long hostId) throws SQLException {
        String sql = """
            SELECT id, quiz_title_snapshot, pin_code, total_questions, player_count, started_at, finished_at
            FROM game_sessions
            WHERE id = ? AND host_id = ?
            """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, sessionId);
            ps.setLong(2, hostId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                return Optional.of(mapSummary(rs));
            }
        }
    }

    static List<PlayerResultRow> loadPlayers(Connection conn, long sessionId) throws SQLException {
        String sql = """
            SELECT final_rank, nickname, total_score, correct_count, correct_response_ms, max_streak
            FROM session_players
            WHERE session_id = ?
            ORDER BY final_rank ASC
            """;
        List<PlayerResultRow> rows = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, sessionId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    rows.add(new PlayerResultRow(
                        rs.getInt("final_rank"),
                        rs.getString("nickname"),
                        rs.getInt("total_score"),
                        rs.getInt("correct_count"),
                        rs.getLong("correct_response_ms"),
                        rs.getInt("max_streak")
                    ));
                }
            }
        }
        return rows;
    }

    static List<QuestionStatRow> loadQuestionStats(Connection conn, long sessionId) throws SQLException {
        String sql = """
            SELECT question_index,
                   MAX(question_prompt_snapshot) AS prompt,
                   COUNT(*) AS total_answers,
                   SUM(is_correct) AS correct_answers,
                   AVG(response_ms) AS avg_response_ms
            FROM session_answers
            WHERE session_id = ?
            GROUP BY question_index
            ORDER BY question_index ASC
            """;
        List<QuestionStatRow> stats = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, sessionId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    int total = rs.getInt("total_answers");
                    int correct = rs.getInt("correct_answers");
                    double accuracy = total == 0 ? 0.0 : Math.round((correct * 1000.0) / total) / 10.0;
                    stats.add(new QuestionStatRow(
                        rs.getInt("question_index"),
                        rs.getString("prompt"),
                        total,
                        correct,
                        accuracy,
                        Math.round(rs.getDouble("avg_response_ms"))
                    ));
                }
            }
        }
        return stats;
    }

    private static long insertSession(Connection conn, CompletedRoomData data) throws SQLException {
        String sql = """
            INSERT INTO game_sessions(quiz_id, host_id, quiz_title_snapshot, pin_code, total_questions, player_count, started_at, finished_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """;
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            if (data.quizId() == null) {
                ps.setNull(1, Types.INTEGER);
            } else {
                ps.setLong(1, data.quizId());
            }
            ps.setLong(2, data.hostId());
            ps.setString(3, data.quizTitleSnapshot());
            ps.setString(4, data.pinCode());
            ps.setInt(5, data.totalQuestions());
            ps.setInt(6, data.players().size());
            ps.setLong(7, data.startedAt().toEpochMilli());
            ps.setLong(8, data.finishedAt().toEpochMilli());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return keys.getLong(1);
            }
        }
    }

    private static void insertPlayers(Connection conn, long sessionId, List<CompletedPlayerData> players) throws SQLException {
        if (players.isEmpty()) {
            return;
        }
        String sql = """
            INSERT INTO session_players(session_id, nickname, final_rank, total_score, correct_count, correct_response_ms, max_streak)
            VALUES (?, ?, ?, ?, ?, ?, ?)
            """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (CompletedPlayerData p : players) {
                ps.setLong(1, sessionId);
                ps.setString(2, p.nickname());
                ps.setInt(3, p.finalRank());
                ps.setInt(4, p.totalScore());
                ps.setInt(5, p.correctCount());
                ps.setLong(6, p.correctResponseMs());
                ps.setInt(7, p.maxStreak());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private static void insertAnswers(Connection conn, long sessionId, List<CompletedAnswerData> answers) throws SQLException {
        if (answers.isEmpty()) {
            return;
        }
        String sql = """
            INSERT INTO session_answers(session_id, question_index, question_prompt_snapshot, player_nickname, selected_option_indices, is_correct, response_ms, points_awarded)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (CompletedAnswerData a : answers) {
                ps.setLong(1, sessionId);
                ps.setInt(2, a.questionIndex());
                ps.setString(3, a.questionPromptSnapshot());
                ps.setString(4, a.playerNickname());
                ps.setString(5, a.selectedOptionIndices());
                ps.setInt(6, a.correct() ? 1 : 0);
                ps.setLong(7, a.responseMs());
                ps.setInt(8, a.pointsAwarded());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private static SessionReportSummary mapSummary(ResultSet rs) throws SQLException {
        return new SessionReportSummary(
            rs.getLong("id"),
            rs.getString("quiz_title_snapshot"),
            rs.getString("pin_code"),
            rs.getInt("total_questions"),
            rs.getInt("player_count"),
            Instant.ofEpochMilli(rs.getLong("started_at")),
            Instant.ofEpochMilli(rs.getLong("finished_at"))
        );
    }
}
