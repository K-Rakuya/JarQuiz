package com.jarquiz.quiz;

import com.jarquiz.storage.Database;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public final class QuizLibrary {
    private final Database db;

    public QuizLibrary(Database db) {
        this.db = db;
    }

    public List<QuizSummary> listByHost(long hostId) {
        return db.read(conn -> QuizSql.listByHost(conn, hostId));
    }

    public Optional<Quiz> findByIdForHost(long quizId, long hostId) {
        return db.read(conn -> QuizSql.findByIdForHost(conn, quizId, hostId));
    }

    public Quiz save(long hostId, QuizDraft draft) {
        QuizDraft validated = QuizValidator.normalizeAndValidate(draft);
        Instant now = Instant.now();
        return db.write(conn -> QuizSql.save(conn, hostId, validated, now));
    }

    public void delete(long quizId, long hostId) {
        db.writeVoid(conn -> QuizSql.delete(conn, quizId, hostId));
    }

    public Quiz importJson(long hostId, String jsonText) {
        QuizDraft draft = SimpleJsonCodec.parseQuizDraft(jsonText);
        return save(hostId, draft);
    }

    public String exportJson(long quizId, long hostId) {
        Quiz quiz = findByIdForHost(quizId, hostId)
            .orElseThrow(() -> new QuizException("Không tìm thấy bộ câu hỏi"));
        return SimpleJsonCodec.formatQuiz(quiz);
    }

    public Quiz importCsv(long hostId, String title, String description, String csvText) {
        QuizDraft draft = SimpleCsvCodec.parseQuizDraft(title, description, csvText);
        return save(hostId, draft);
    }

    public String exportCsv(long quizId, long hostId) {
        Quiz quiz = findByIdForHost(quizId, hostId)
            .orElseThrow(() -> new QuizException("Không tìm thấy bộ câu hỏi"));
        return SimpleCsvCodec.formatQuiz(quiz);
    }

    public void seedSampleQuizIfEmpty(long hostId) {
        if (!listByHost(hostId).isEmpty()) {
            return;
        }
        QuizDraft sample = QuizValidator.normalizeAndValidate(SampleQuizFactory.createSampleDraft());
        Instant now = Instant.now();
        db.writeVoid(conn -> {
            if (QuizSql.listByHost(conn, hostId).isEmpty()) {
                QuizSql.save(conn, hostId, sample, now);
            }
        });
    }
}
