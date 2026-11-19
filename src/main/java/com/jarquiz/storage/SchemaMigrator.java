package com.jarquiz.storage;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

final class SchemaMigrator {
    private static final String[] DDL_STATEMENTS = {
        """
        CREATE TABLE IF NOT EXISTS hosts (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            username TEXT NOT NULL UNIQUE,
            display_name TEXT NOT NULL,
            password_hash TEXT NOT NULL,
            password_salt TEXT NOT NULL,
            created_at INTEGER NOT NULL
        )
        """,
        """
        CREATE TABLE IF NOT EXISTS quizzes (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            host_id INTEGER NOT NULL REFERENCES hosts(id) ON DELETE CASCADE,
            title TEXT NOT NULL,
            description TEXT NOT NULL,
            created_at INTEGER NOT NULL,
            updated_at INTEGER NOT NULL
        )
        """,
        """
        CREATE TABLE IF NOT EXISTS questions (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            quiz_id INTEGER NOT NULL REFERENCES quizzes(id) ON DELETE CASCADE,
            position INTEGER NOT NULL,
            question_type TEXT NOT NULL,
            prompt TEXT NOT NULL,
            time_limit_sec INTEGER NOT NULL,
            base_points INTEGER NOT NULL
        )
        """,
        """
        CREATE TABLE IF NOT EXISTS question_options (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            question_id INTEGER NOT NULL REFERENCES questions(id) ON DELETE CASCADE,
            position INTEGER NOT NULL,
            label TEXT NOT NULL,
            is_correct INTEGER NOT NULL
        )
        """,
        """
        CREATE TABLE IF NOT EXISTS game_sessions (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            quiz_id INTEGER REFERENCES quizzes(id) ON DELETE SET NULL,
            host_id INTEGER NOT NULL REFERENCES hosts(id) ON DELETE CASCADE,
            quiz_title_snapshot TEXT NOT NULL,
            pin_code TEXT NOT NULL,
            total_questions INTEGER NOT NULL,
            player_count INTEGER NOT NULL,
            started_at INTEGER NOT NULL,
            finished_at INTEGER NOT NULL
        )
        """,
        """
        CREATE TABLE IF NOT EXISTS session_players (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            session_id INTEGER NOT NULL REFERENCES game_sessions(id) ON DELETE CASCADE,
            nickname TEXT NOT NULL,
            final_rank INTEGER NOT NULL,
            total_score INTEGER NOT NULL,
            correct_count INTEGER NOT NULL,
            correct_response_ms INTEGER NOT NULL,
            max_streak INTEGER NOT NULL
        )
        """,
        """
        CREATE TABLE IF NOT EXISTS session_answers (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            session_id INTEGER NOT NULL REFERENCES game_sessions(id) ON DELETE CASCADE,
            question_index INTEGER NOT NULL,
            question_prompt_snapshot TEXT NOT NULL,
            player_nickname TEXT NOT NULL,
            selected_option_indices TEXT NOT NULL,
            is_correct INTEGER NOT NULL,
            response_ms INTEGER NOT NULL,
            points_awarded INTEGER NOT NULL
        )
        """,
        "CREATE INDEX IF NOT EXISTS idx_quizzes_host ON quizzes(host_id)",
        "CREATE INDEX IF NOT EXISTS idx_questions_quiz ON questions(quiz_id, position)",
        "CREATE INDEX IF NOT EXISTS idx_options_question ON question_options(question_id, position)",
        "CREATE INDEX IF NOT EXISTS idx_sessions_host ON game_sessions(host_id, finished_at DESC)",
        "CREATE INDEX IF NOT EXISTS idx_session_players_session ON session_players(session_id, final_rank)",
        "CREATE INDEX IF NOT EXISTS idx_session_answers_session ON session_answers(session_id, question_index)"
    };

    private SchemaMigrator() {
    }

    static void migrate(Connection conn) throws SQLException {
        try (Statement stmt = conn.createStatement()) {
            for (String ddl : DDL_STATEMENTS) {
                stmt.execute(ddl);
            }
        }
    }
}
