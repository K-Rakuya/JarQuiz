package com.jarquiz.report;

import com.jarquiz.storage.Database;

import java.util.List;
import java.util.Optional;

public final class ReportArchive {
    private final Database db;

    public ReportArchive(Database db) {
        this.db = db;
    }

    public long saveCompletedRoom(CompletedRoomData data) {
        return db.write(conn -> ReportSql.insertCompletedRoom(conn, data));
    }

    public List<SessionReportSummary> listByHost(long hostId) {
        return db.read(conn -> ReportSql.listByHost(conn, hostId));
    }

    public Optional<SessionReportDetail> findDetailForHost(long sessionId, long hostId) {
        return db.read(conn -> {
            Optional<SessionReportSummary> summary = ReportSql.findSummaryForHost(conn, sessionId, hostId);
            if (summary.isEmpty()) {
                return Optional.empty();
            }
            List<PlayerResultRow> players = ReportSql.loadPlayers(conn, sessionId);
            List<QuestionStatRow> stats = ReportSql.loadQuestionStats(conn, sessionId);
            QuestionStatRow hardest = pickHardestQuestion(stats);
            return Optional.of(new SessionReportDetail(summary.get(), players, stats, hardest));
        });
    }

    public Optional<String> exportCsvForHost(long sessionId, long hostId) {
        return findDetailForHost(sessionId, hostId).map(ReportCsvFormatter::format);
    }

    private static QuestionStatRow pickHardestQuestion(List<QuestionStatRow> stats) {
        if (stats.isEmpty()) {
            return null;
        }
        QuestionStatRow hardest = stats.get(0);
        for (int i = 1; i < stats.size(); i++) {
            QuestionStatRow candidate = stats.get(i);
            if (candidate.accuracyPercent() < hardest.accuracyPercent()) {
                hardest = candidate;
            }
        }
        return hardest;
    }
}
