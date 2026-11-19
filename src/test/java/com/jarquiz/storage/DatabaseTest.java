package com.jarquiz.storage;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DatabaseTest {
    @Test
    void opensDatabaseWithWalForeignKeysAndAllSevenTables(@TempDir Path dir) {
        try (Database db = Database.open(dir.resolve("nested/test.db"))) {
            String journal = db.read(conn -> singleString(conn, "PRAGMA journal_mode"));
            int fk = db.read(conn -> singleInt(conn, "PRAGMA foreign_keys"));
            List<String> tables = db.read(DatabaseTest::listTables);

            assertEquals("wal", journal.toLowerCase());
            assertEquals(1, fk);
            assertTrue(tables.containsAll(List.of(
                "hosts", "quizzes", "questions", "question_options",
                "game_sessions", "session_players", "session_answers"
            )));
        }
    }

    @Test
    void rollsBackWriteTransactionOnException(@TempDir Path dir) {
        try (Database db = Database.open(dir.resolve("rollback.db"))) {
            assertThrows(IllegalStateException.class, () -> db.writeVoid(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO hosts(username, display_name, password_hash, password_salt, created_at) VALUES (?, ?, ?, ?, ?)"
                )) {
                    ps.setString(1, "alice");
                    ps.setString(2, "Alice");
                    ps.setString(3, "hash");
                    ps.setString(4, "salt");
                    ps.setLong(5, 1000L);
                    ps.executeUpdate();
                }
                throw new IllegalStateException("forced rollback");
            }));

            int count = db.read(conn -> singleInt(conn, "SELECT COUNT(*) FROM hosts"));
            assertEquals(0, count);
        }
    }

    @Test
    void handlesConcurrentReadersAndWritersWithoutSqliteBusy(@TempDir Path dir) throws Exception {
        try (Database db = Database.open(dir.resolve("concurrent.db"));
             ExecutorService pool = Executors.newFixedThreadPool(20)) {
            int writers = 10;
            int readers = 10;
            CountDownLatch startGate = new CountDownLatch(1);
            List<Future<?>> futures = new ArrayList<>();

            for (int w = 0; w < writers; w++) {
                int writerIndex = w;
                futures.add(pool.submit(() -> {
                    startGate.await();
                    for (int step = 0; step < 10; step++) {
                        int seq = step;
                        db.writeVoid(conn -> {
                            try (PreparedStatement ps = conn.prepareStatement(
                                "INSERT INTO hosts(username, display_name, password_hash, password_salt, created_at) VALUES (?, ?, ?, ?, ?)"
                            )) {
                                ps.setString(1, "user_" + writerIndex + "_" + seq);
                                ps.setString(2, "User " + writerIndex);
                                ps.setString(3, "hash");
                                ps.setString(4, "salt");
                                ps.setLong(5, System.currentTimeMillis());
                                ps.executeUpdate();
                            }
                        });
                    }
                    return null;
                }));
            }

            for (int r = 0; r < readers; r++) {
                futures.add(pool.submit(() -> {
                    startGate.await();
                    for (int step = 0; step < 20; step++) {
                        int count = db.read(conn -> singleInt(conn, "SELECT COUNT(*) FROM hosts"));
                        assertTrue(count >= 0);
                    }
                    return null;
                }));
            }

            startGate.countDown();
            for (Future<?> future : futures) {
                future.get(15, TimeUnit.SECONDS);
            }

            int totalHosts = db.read(conn -> singleInt(conn, "SELECT COUNT(*) FROM hosts"));
            assertEquals(100, totalHosts);
        }
    }

    private static String singleString(Connection conn, String sql) throws SQLException {
        try (Statement stmt = conn.createStatement(); ResultSet rs = stmt.executeQuery(sql)) {
            rs.next();
            return rs.getString(1);
        }
    }

    private static int singleInt(Connection conn, String sql) throws SQLException {
        try (Statement stmt = conn.createStatement(); ResultSet rs = stmt.executeQuery(sql)) {
            rs.next();
            return rs.getInt(1);
        }
    }

    private static List<String> listTables(Connection conn) throws SQLException {
        List<String> names = new ArrayList<>();
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT name FROM sqlite_master WHERE type='table'")) {
            while (rs.next()) {
                names.add(rs.getString(1));
            }
        }
        return names;
    }
}
