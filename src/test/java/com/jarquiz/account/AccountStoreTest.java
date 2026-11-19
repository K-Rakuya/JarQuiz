package com.jarquiz.account;

import com.jarquiz.storage.Database;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AccountStoreTest {
    @Test
    void registersAndAuthenticatesCaseInsensitiveUsername(@TempDir Path dir) {
        try (Database db = Database.open(dir.resolve("accounts.db"))) {
            AccountStore store = new AccountStore(db);
            HostAccount created = store.register("Teacher_01", "Cô Lan", "secret123");
            HostAccount authed = store.authenticate("teacher_01", "secret123");

            assertEquals("teacher_01", created.username());
            assertEquals("Cô Lan", authed.displayName());
            assertEquals(created.id(), authed.id());
            assertTrue(store.findById(created.id()).isPresent());
        }
    }

    @Test
    void rejectsDuplicateUsernameAndInvalidCredentials(@TempDir Path dir) {
        try (Database db = Database.open(dir.resolve("accounts-err.db"))) {
            AccountStore store = new AccountStore(db);
            store.register("Minh.Khoa", "Minh Khoa", "pass1234");

            AuthException dup = assertThrows(AuthException.class,
                () -> store.register("minh.khoa", "Other", "pass1234"));
            assertEquals(AuthException.Code.USERNAME_TAKEN, dup.code());

            assertThrows(AuthException.class, () -> store.register("ab", "Short", "pass1234"));
            assertThrows(AuthException.class, () -> store.register("valid_user", "", "pass1234"));
            assertThrows(AuthException.class, () -> store.register("valid_user", "Name", "12345"));
            assertThrows(AuthException.class, () -> store.authenticate("minh.khoa", "wrong"));
            assertThrows(AuthException.class, () -> store.authenticate("unknown", "pass1234"));
        }
    }

    @Test
    void ensureDefaultHostIsIdempotent(@TempDir Path dir) {
        try (Database db = Database.open(dir.resolve("demo.db"))) {
            AccountStore store = new AccountStore(db);
            HostAccount first = store.ensureDefaultHost();
            HostAccount second = store.ensureDefaultHost();
            HostAccount authed = store.authenticate("host", "host123");

            assertEquals(first.id(), second.id());
            assertEquals(first.id(), authed.id());
            assertEquals("Giảng viên Demo", authed.displayName());
        }
    }
}
