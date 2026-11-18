package com.jarquiz.account;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.Optional;

final class AccountSql {
    private AccountSql() {
    }

    static Optional<StoredHost> findByUsername(Connection conn, String username) throws SQLException {
        String sql = "SELECT id, username, display_name, password_hash, password_salt, created_at FROM hosts WHERE username = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, username);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                return Optional.of(mapStoredHost(rs));
            }
        }
    }

    static Optional<HostAccount> findById(Connection conn, long id) throws SQLException {
        String sql = "SELECT id, username, display_name, created_at FROM hosts WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                return Optional.of(new HostAccount(
                    rs.getLong("id"),
                    rs.getString("username"),
                    rs.getString("display_name"),
                    Instant.ofEpochMilli(rs.getLong("created_at"))
                ));
            }
        }
    }

    static HostAccount insert(
        Connection conn,
        String username,
        String displayName,
        String passwordHash,
        String passwordSalt,
        Instant createdAt
    ) throws SQLException {
        String sql = "INSERT INTO hosts(username, display_name, password_hash, password_salt, created_at) VALUES (?, ?, ?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, username);
            ps.setString(2, displayName);
            ps.setString(3, passwordHash);
            ps.setString(4, passwordSalt);
            ps.setLong(5, createdAt.toEpochMilli());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return new HostAccount(keys.getLong(1), username, displayName, createdAt);
            }
        }
    }

    private static StoredHost mapStoredHost(ResultSet rs) throws SQLException {
        HostAccount account = new HostAccount(
            rs.getLong("id"),
            rs.getString("username"),
            rs.getString("display_name"),
            Instant.ofEpochMilli(rs.getLong("created_at"))
        );
        return new StoredHost(
            account,
            rs.getString("password_hash"),
            rs.getString("password_salt")
        );
    }

    record StoredHost(HostAccount account, String passwordHash, String passwordSalt) {
    }
}
