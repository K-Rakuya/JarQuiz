package com.jarquiz.storage;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.ReentrantReadWriteLock;

public final class Database implements AutoCloseable {
    private final String jdbcUrl;
    private final ReentrantReadWriteLock lock = new ReentrantReadWriteLock();
    private final AtomicBoolean closed = new AtomicBoolean(false);

    private Database(String jdbcUrl) {
        this.jdbcUrl = jdbcUrl;
    }

    public static Database open(Path dbPath) {
        try {
            Path absPath = dbPath.toAbsolutePath();
            Path parent = absPath.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Database db = new Database("jdbc:sqlite:" + absPath);
            db.initializeSchema();
            return db;
        } catch (IOException e) {
            throw new StorageException("Failed to prepare database directory", e);
        }
    }

    public <T> T read(SqlWork<T> work) {
        ensureOpen();
        lock.readLock().lock();
        try (Connection conn = openConnection()) {
            return work.execute(conn);
        } catch (SQLException e) {
            throw new StorageException("Database read failed", e);
        } finally {
            lock.readLock().unlock();
        }
    }

    public <T> T write(SqlWork<T> work) {
        ensureOpen();
        lock.writeLock().lock();
        try (Connection conn = openConnection()) {
            conn.setAutoCommit(false);
            try {
                T result = work.execute(conn);
                conn.commit();
                return result;
            } catch (Throwable failure) {
                rollbackQuietly(conn, failure);
                if (failure instanceof StorageException se) {
                    throw se;
                }
                if (failure instanceof RuntimeException re) {
                    throw re;
                }
                throw new StorageException("Database write failed", failure);
            }
        } catch (SQLException e) {
            throw new StorageException("Database write transaction failed", e);
        } finally {
            lock.writeLock().unlock();
        }
    }

    public void writeVoid(SqlVoidWork work) {
        write(conn -> {
            work.execute(conn);
            return null;
        });
    }

    @Override
    public void close() {
        closed.set(true);
    }

    private void initializeSchema() {
        lock.writeLock().lock();
        try (Connection conn = openConnection()) {
            // WAL allows concurrent reads while serializing writes via RWLock.
            try (Statement stmt = conn.createStatement()) {
                stmt.execute("PRAGMA journal_mode=WAL");
                stmt.execute("PRAGMA synchronous=NORMAL");
            }
            conn.setAutoCommit(false);
            try {
                SchemaMigrator.migrate(conn);
                conn.commit();
            } catch (Throwable failure) {
                rollbackQuietly(conn, failure);
                throw new StorageException("Database schema migration failed", failure);
            }
        } catch (SQLException e) {
            throw new StorageException("Failed to open SQLite database", e);
        } finally {
            lock.writeLock().unlock();
        }
    }

    private Connection openConnection() throws SQLException {
        Connection conn = DriverManager.getConnection(jdbcUrl);
        try (Statement stmt = conn.createStatement()) {
            stmt.execute("PRAGMA foreign_keys=ON");
            stmt.execute("PRAGMA busy_timeout=5000");
        }
        return conn;
    }

    private void ensureOpen() {
        if (closed.get()) {
            throw new StorageException("Database is already closed");
        }
    }

    private static void rollbackQuietly(Connection conn, Throwable failure) {
        try {
            conn.rollback();
        } catch (SQLException rollbackError) {
            failure.addSuppressed(rollbackError);
        }
    }
}
