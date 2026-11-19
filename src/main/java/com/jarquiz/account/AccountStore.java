package com.jarquiz.account;

import com.jarquiz.account.AuthException.Code;
import com.jarquiz.storage.Database;

import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

public final class AccountStore {
    private static final Pattern USERNAME_PATTERN = Pattern.compile("^[a-zA-Z0-9_.-]{3,32}$");
    private static final String DEMO_USERNAME = "host";
    private static final String DEMO_DISPLAY_NAME = "Giảng viên Demo";
    private static final String DEMO_PASSWORD = "host123";

    private final Database db;
    private final PasswordHasher hasher = new PasswordHasher();

    public AccountStore(Database db) {
        this.db = db;
    }

    public HostAccount register(String username, String displayName, String rawPassword) {
        String normalizedUser = normalizeUsername(username);
        String cleanDisplay = normalizeDisplayName(displayName);
        validatePassword(rawPassword);

        PasswordHasher.HashedPassword hashed = hasher.hash(rawPassword);
        Instant now = Instant.now();

        return db.write(conn -> {
            if (AccountSql.findByUsername(conn, normalizedUser).isPresent()) {
                throw new AuthException(Code.USERNAME_TAKEN, "Tên đăng nhập đã tồn tại");
            }
            return AccountSql.insert(conn, normalizedUser, cleanDisplay, hashed.hashBase64(), hashed.saltBase64(), now);
        });
    }

    public HostAccount authenticate(String username, String rawPassword) {
        if (username == null || rawPassword == null || username.isBlank() || rawPassword.isEmpty()) {
            throw new AuthException(Code.INVALID_CREDENTIALS, "Tên đăng nhập hoặc mật khẩu không đúng");
        }
        String normalizedUser = username.trim().toLowerCase(Locale.ROOT);
        Optional<AccountSql.StoredHost> stored = db.read(conn -> AccountSql.findByUsername(conn, normalizedUser));
        if (stored.isEmpty() || !hasher.verify(rawPassword, stored.get().passwordHash(), stored.get().passwordSalt())) {
            throw new AuthException(Code.INVALID_CREDENTIALS, "Tên đăng nhập hoặc mật khẩu không đúng");
        }
        return stored.get().account();
    }

    public Optional<HostAccount> findById(long id) {
        return db.read(conn -> AccountSql.findById(conn, id));
    }

    public HostAccount ensureDefaultHost() {
        Optional<AccountSql.StoredHost> existing = db.read(conn -> AccountSql.findByUsername(conn, DEMO_USERNAME));
        if (existing.isPresent()) {
            return existing.get().account();
        }
        PasswordHasher.HashedPassword hashed = hasher.hash(DEMO_PASSWORD);
        Instant now = Instant.now();
        return db.write(conn -> {
            Optional<AccountSql.StoredHost> recheck = AccountSql.findByUsername(conn, DEMO_USERNAME);
            if (recheck.isPresent()) {
                return recheck.get().account();
            }
            return AccountSql.insert(conn, DEMO_USERNAME, DEMO_DISPLAY_NAME, hashed.hashBase64(), hashed.saltBase64(), now);
        });
    }

    private static String normalizeUsername(String username) {
        if (username == null) {
            throw new AuthException(Code.INVALID_INPUT, "Tên đăng nhập không được để trống");
        }
        String trimmed = username.trim();
        if (!USERNAME_PATTERN.matcher(trimmed).matches()) {
            throw new AuthException(Code.INVALID_INPUT, "Tên đăng nhập phải dài 3-32 ký tự (chữ, số, _, ., -)");
        }
        return trimmed.toLowerCase(Locale.ROOT);
    }

    private static String normalizeDisplayName(String displayName) {
        if (displayName == null) {
            throw new AuthException(Code.INVALID_INPUT, "Tên hiển thị không được để trống");
        }
        String trimmed = displayName.trim();
        if (trimmed.isEmpty() || trimmed.length() > 60) {
            throw new AuthException(Code.INVALID_INPUT, "Tên hiển thị phải dài từ 1 đến 60 ký tự");
        }
        return trimmed;
    }

    private static void validatePassword(String rawPassword) {
        if (rawPassword == null || rawPassword.length() < 6) {
            throw new AuthException(Code.INVALID_INPUT, "Mật khẩu phải có ít nhất 6 ký tự");
        }
    }
}
