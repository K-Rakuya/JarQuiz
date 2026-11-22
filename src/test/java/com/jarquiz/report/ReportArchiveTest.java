package com.jarquiz.report;

import com.jarquiz.account.AccountStore;
import com.jarquiz.account.HostAccount;
import com.jarquiz.storage.Database;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReportArchiveTest {
    @Test
    void savesSessionComputesQuestionStatsAndListsNewestFirst(@TempDir Path dir) {
        try (Database db = Database.open(dir.resolve("report.db"))) {
            HostAccount host = new AccountStore(db).register("mung", "Nguyen Mung", "secret123");
            ReportArchive archive = new ReportArchive(db);

            Instant t0 = Instant.parse("2026-11-25T07:00:00Z");
            long olderId = archive.saveCompletedRoom(new CompletedRoomData(
                null, host.id(), "Quiz cũ", "111222", 1, t0, t0.plusSeconds(60),
                List.of(new CompletedPlayerData("An", 1, 900, 1, 2000, 1)),
                List.of(new CompletedAnswerData(0, "Q0", "An", "0", true, 2000, 900))
            ));

            Instant t1 = t0.plusSeconds(300);
            long newerId = archive.saveCompletedRoom(new CompletedRoomData(
                null, host.id(), "Quiz mới", "333444", 2, t1, t1.plusSeconds(90),
                List.of(
                    new CompletedPlayerData("Bình", 1, 1800, 2, 3000, 2),
                    new CompletedPlayerData("Chi", 2, 950, 1, 1500, 1)
                ),
                List.of(
                    new CompletedAnswerData(0, "Câu dễ", "Bình", "0", true, 1000, 950),
                    new CompletedAnswerData(0, "Câu dễ", "Chi", "0", true, 1500, 950),
                    new CompletedAnswerData(1, "Câu khó, \"nâng cao\"", "Bình", "1", true, 2000, 850),
                    new CompletedAnswerData(1, "Câu khó, \"nâng cao\"", "Chi", "0", false, 4000, 0)
                )
            ));

            List<SessionReportSummary> list = archive.listByHost(host.id());
            assertEquals(2, list.size());
            assertEquals(newerId, list.get(0).sessionId());
            assertEquals(olderId, list.get(1).sessionId());

            SessionReportDetail detail = archive.findDetailForHost(newerId, host.id()).orElseThrow();
            assertEquals(2, detail.players().size());
            assertEquals(2, detail.questionStats().size());
            assertEquals(100.0, detail.questionStats().get(0).accuracyPercent());
            assertEquals(50.0, detail.questionStats().get(1).accuracyPercent());
            assertEquals(3000L, detail.questionStats().get(1).averageResponseMs());
            assertNotNull(detail.hardestQuestion());
            assertEquals(1, detail.hardestQuestion().questionIndex());
        }
    }

    @Test
    void exportsCsvWithUtf8BomAndEscapedVietnameseFields(@TempDir Path dir) {
        try (Database db = Database.open(dir.resolve("report-csv.db"))) {
            HostAccount host = new AccountStore(db).register("mung2", "Nguyen Mung", "secret123");
            ReportArchive archive = new ReportArchive(db);

            Instant now = Instant.parse("2026-11-25T08:00:00Z");
            long id = archive.saveCompletedRoom(new CompletedRoomData(
                null, host.id(), "Đề \"Java\", Phần 1", "555666", 1, now, now.plusSeconds(30),
                List.of(new CompletedPlayerData("An, \"Pro\"", 1, 1000, 1, 1200, 1)),
                List.of(new CompletedAnswerData(0, "Câu hỏi, \"ví dụ\"", "An, \"Pro\"", "0", true, 1200, 1000))
            ));

            String csv = archive.exportCsvForHost(id, host.id()).orElseThrow();
            assertTrue(csv.startsWith("\uFEFF"));
            assertTrue(csv.contains("\"Đề \"\"Java\"\", Phần 1\""));
            assertTrue(csv.contains("\"An, \"\"Pro\"\"\""));
            assertTrue(csv.contains("\"Câu hỏi, \"\"ví dụ\"\"\""));
        }
    }

    @Test
    void preservesReportSnapshotWhenSourceQuizIsDeleted(@TempDir Path dir) {
        try (Database db = Database.open(dir.resolve("report-snap.db"))) {
            HostAccount host = new AccountStore(db).register("mung3", "Nguyen Mung", "secret123");
            ReportArchive archive = new ReportArchive(db);

            long quizId = db.write(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO quizzes(host_id, title, description, created_at, updated_at) VALUES (?, ?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS
                )) {
                    ps.setLong(1, host.id());
                    ps.setString(2, "Quiz sẽ bị xóa");
                    ps.setString(3, "");
                    ps.setLong(4, 1000L);
                    ps.setLong(5, 1000L);
                    ps.executeUpdate();
                    try (ResultSet keys = ps.getGeneratedKeys()) {
                        keys.next();
                        return keys.getLong(1);
                    }
                }
            });

            Instant now = Instant.parse("2026-11-25T09:00:00Z");
            long sessionId = archive.saveCompletedRoom(new CompletedRoomData(
                quizId, host.id(), "Quiz sẽ bị xóa", "777888", 1, now, now.plusSeconds(45),
                List.of(new CompletedPlayerData("Hải", 1, 900, 1, 1500, 1)),
                List.of(new CompletedAnswerData(0, "Câu snapshot", "Hải", "0", true, 1500, 900))
            ));

            db.writeVoid(conn -> {
                try (PreparedStatement ps = conn.prepareStatement("DELETE FROM quizzes WHERE id = ?")) {
                    ps.setLong(1, quizId);
                    ps.executeUpdate();
                }
            });

            SessionReportDetail detail = archive.findDetailForHost(sessionId, host.id()).orElseThrow();
            assertEquals("Quiz sẽ bị xóa", detail.summary().quizTitle());
            assertEquals("Câu snapshot", detail.questionStats().get(0).prompt());
        }
    }

    @Test
    void deniesAccessToOtherHostReports(@TempDir Path dir) {
        try (Database db = Database.open(dir.resolve("report-auth.db"))) {
            AccountStore accounts = new AccountStore(db);
            HostAccount hostA = accounts.register("hosta", "Host A", "secret123");
            HostAccount hostB = accounts.register("hostb", "Host B", "secret123");
            ReportArchive archive = new ReportArchive(db);

            Instant now = Instant.now();
            long sessionId = archive.saveCompletedRoom(new CompletedRoomData(
                null, hostA.id(), "Private Quiz", "999000", 1, now, now.plusSeconds(10),
                List.of(), List.of()
            ));

            assertEquals(Optional.empty(), archive.findDetailForHost(sessionId, hostB.id()));
            assertEquals(Optional.empty(), archive.exportCsvForHost(sessionId, hostB.id()));
        }
    }
}
