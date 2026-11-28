package com.jarquiz.web;

import com.jarquiz.account.AccountStore;
import com.jarquiz.account.HostAccount;
import com.jarquiz.quiz.Quiz;
import com.jarquiz.quiz.QuizDraft;
import com.jarquiz.quiz.QuizDraft.OptionDraft;
import com.jarquiz.quiz.QuizDraft.QuestionDraft;
import com.jarquiz.quiz.QuizLibrary;
import com.jarquiz.quiz.QuestionType;
import com.jarquiz.report.CompletedPlayerData;
import com.jarquiz.report.CompletedRoomData;
import com.jarquiz.report.ReportArchive;
import com.jarquiz.storage.Database;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WebSecurityTest {
    @Test
    void escapesHtmlCharactersAndPreservesVietnamese() {
        String raw = "<script>alert(\"Tiếng Việt & 'XSS'\")</script>";
        String escaped = Html.esc(raw);
        assertEquals("&lt;script&gt;alert(&quot;Tiếng Việt &amp; &#39;XSS&#39;&quot;)&lt;/script&gt;", escaped);
    }

    @Test
    void redirectsUnauthenticatedHostRoutesAndEnforcesCsrfAndOwnership(@TempDir Path dir) throws Exception {
        Path dbPath = dir.resolve("sec.db");
        long hostAQuizId;
        long hostASessionId;

        try (Database db = Database.open(dbPath)) {
            AccountStore accounts = new AccountStore(db);
            HostAccount hostA = accounts.register("host_a", "Host A", "secret123");
            accounts.register("host_b", "Host B", "secret123");

            Quiz quizA = new QuizLibrary(db).save(hostA.id(), new QuizDraft(
                null, "Private Quiz A", "",
                List.of(new QuestionDraft(QuestionType.TRUE_FALSE, "Đúng?", 15, 1000,
                    List.of(new OptionDraft("Đúng", true), new OptionDraft("Sai", false))))
            ));
            hostAQuizId = quizA.id();

            Instant now = Instant.now();
            hostASessionId = new ReportArchive(db).saveCompletedRoom(new CompletedRoomData(
                hostAQuizId, hostA.id(), "Private Quiz A", "123456", 1, now, now.plusSeconds(30),
                List.of(new CompletedPlayerData("An", 1, 900, 1, 1000, 1)),
                List.of()
            ));
        }

        try (JarQuizServer server = JarQuizServer.start(0, dbPath)) {
            String base = "http://localhost:" + server.getPort();
            HttpClient client = HttpClient.newBuilder()
                .cookieHandler(new CookieManager())
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();

            HttpResponse<String> unauthDash = client.send(
                HttpRequest.newBuilder(URI.create(base + "/host/dashboard")).GET().build(),
                HttpResponse.BodyHandlers.ofString()
            );
            assertEquals(302, unauthDash.statusCode());
            assertTrue(unauthDash.headers().firstValue("Location").orElse("").endsWith("/login"));

            HttpResponse<String> unauthPost = client.send(
                HttpRequest.newBuilder(URI.create(base + "/host/quizzes/save"))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString("title=Hijack"))
                    .build(),
                HttpResponse.BodyHandlers.ofString()
            );
            assertEquals(302, unauthPost.statusCode());

            HttpResponse<String> loginHostB = client.send(
                HttpRequest.newBuilder(URI.create(base + "/login"))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString("username=host_b&password=secret123"))
                    .build(),
                HttpResponse.BodyHandlers.ofString()
            );
            assertEquals(302, loginHostB.statusCode());
            assertTrue(loginHostB.headers().firstValue("Location").orElse("").endsWith("/host/dashboard"));

            HttpResponse<String> missingCsrf = client.send(
                HttpRequest.newBuilder(URI.create(base + "/host/quizzes/save"))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString("title=NoCsrf"))
                    .build(),
                HttpResponse.BodyHandlers.ofString()
            );
            assertEquals(403, missingCsrf.statusCode());

            HttpResponse<String> foreignQuizExport = client.send(
                HttpRequest.newBuilder(URI.create(base + "/host/quizzes/" + hostAQuizId + "/export?format=json"))
                    .GET().build(),
                HttpResponse.BodyHandlers.ofString()
            );
            assertEquals(404, foreignQuizExport.statusCode());

            HttpResponse<String> foreignReportCsv = client.send(
                HttpRequest.newBuilder(URI.create(base + "/host/reports/" + hostASessionId + "/export.csv"))
                    .GET().build(),
                HttpResponse.BodyHandlers.ofString()
            );
            assertEquals(404, foreignReportCsv.statusCode());
        }
    }
}
