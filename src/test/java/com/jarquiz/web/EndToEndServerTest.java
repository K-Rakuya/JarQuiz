package com.jarquiz.web;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import java.net.CookieManager;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EndToEndServerTest {
    private static final Pattern CSRF_PATTERN = Pattern.compile("name=\"_csrf\" value=\"([^\"]+)\"");
    private static final Pattern QUIZ_EDIT_PATTERN = Pattern.compile("/host/quizzes/(\\d+)/edit");
    private static final Pattern REPORT_DETAIL_PATTERN = Pattern.compile("/host/reports/(\\d+)\"");

    @Test
    @Timeout(30)
    void runsFullHostAndMultiPlayerLiveQuizLifecycleOverHttpAndSse(@TempDir Path dir) throws Exception {
        try (ExecutorService ssePool = Executors.newCachedThreadPool();
             JarQuizServer server = JarQuizServer.start(0, dir.resolve("e2e.db"))) {
            String base = "http://localhost:" + server.getPort();

            HttpClient hostClient = HttpClient.newBuilder()
                .cookieHandler(new CookieManager())
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();

            HttpResponse<String> homeResp = hostClient.send(
                HttpRequest.newBuilder(URI.create(base + "/")).GET().build(),
                HttpResponse.BodyHandlers.ofString()
            );
            assertEquals(200, homeResp.statusCode());
            assertTrue(homeResp.body().contains("Tham gia phòng thi"));
            assertTrue(homeResp.body().contains("page-stage"));
            assertTrue(homeResp.body().contains("hero-split"));
            assertTrue(homeResp.body().contains("id=\"themeToggle\""));
            assertTrue(homeResp.body().contains("jarquiz-theme"));
            assertFalse(homeResp.body().contains("<%@"));

            HttpResponse<String> cssResp = hostClient.send(
                HttpRequest.newBuilder(URI.create(base + "/assets/css/app.css")).GET().build(),
                HttpResponse.BodyHandlers.ofString()
            );
            assertEquals(200, cssResp.statusCode());
            assertTrue(cssResp.body().contains("--bg: #F4F7FB"));
            assertTrue(cssResp.body().contains("@view-transition"));

            HttpResponse<String> themeJsResp = hostClient.send(
                HttpRequest.newBuilder(URI.create(base + "/assets/js/theme.js")).GET().build(),
                HttpResponse.BodyHandlers.ofString()
            );
            assertEquals(200, themeJsResp.statusCode());

            HttpResponse<String> dashAfterLogin = postForm(hostClient, base + "/login",
                "username=host&password=host123");
            assertEquals(200, dashAfterLogin.statusCode());
            assertTrue(dashAfterLogin.body().contains("Kiến thức Java &amp; Mạng máy tính"));
            String csrf = extractFirst(CSRF_PATTERN, dashAfterLogin.body());

            String quizForm = "_csrf=" + enc(csrf)
                + "&title=" + enc("Đề E2E Tổng Hợp")
                + "&description=" + enc("Kiểm thử toàn trình")
                + "&questionCount=3"
                + "&q_0_type=SINGLE_CHOICE&q_0_time=20&q_0_points=1000&q_0_prompt=" + enc("Câu 1?")
                + "&q_0_opt_0=A&q_0_opt_1=B&q_0_correct=0"
                + "&q_1_type=TRUE_FALSE&q_1_time=20&q_1_points=1000&q_1_prompt=" + enc("Câu 2?")
                + "&q_1_opt_0=" + enc("Đúng") + "&q_1_opt_1=" + enc("Sai") + "&q_1_correct=1"
                + "&q_2_type=MULTI_SELECT&q_2_time=20&q_2_points=1000&q_2_prompt=" + enc("Câu 3?")
                + "&q_2_opt_0=X&q_2_opt_1=Y&q_2_opt_2=Z&q_2_correct=0&q_2_correct=2";

            HttpResponse<String> afterSave = postForm(hostClient, base + "/host/quizzes/save", quizForm);
            assertEquals(200, afterSave.statusCode());
            String createdQuizId = extractFirst(QUIZ_EDIT_PATTERN, afterSave.body());
            String freshCsrf = extractFirst(CSRF_PATTERN, afterSave.body());

            HttpResponse<String> roomPage = postForm(hostClient, base + "/host/rooms/create",
                "_csrf=" + enc(freshCsrf) + "&quizId=" + createdQuizId + "&maxPlayers=30&revealDurationSec=6");
            assertEquals(200, roomPage.statusCode());
            String pin = roomPage.uri().getPath().substring("/host/rooms/".length());
            assertEquals(6, pin.length());

            List<String> hostSseLines = new CopyOnWriteArrayList<>();
            startSseListener(ssePool, hostClient, base + "/api/rooms/" + pin + "/events?role=host", hostSseLines);
            waitForLineContaining(hostSseLines, "\"phase\":\"LOBBY\"");

            List<HttpClient> players = List.of(newCookieClient(), newCookieClient(), newCookieClient());
            List<String> names = List.of("An", "Bình", "Chi");
            List<List<String>> playerSseLines = List.of(
                new CopyOnWriteArrayList<>(),
                new CopyOnWriteArrayList<>(),
                new CopyOnWriteArrayList<>()
            );

            for (int i = 0; i < 3; i++) {
                HttpResponse<String> joinResp = postForm(players.get(i), base + "/play/join",
                    "pin=" + pin + "&nickname=" + enc(names.get(i)));
                assertEquals(200, joinResp.statusCode());
                assertTrue(joinResp.body().contains(names.get(i)));
                startSseListener(ssePool, players.get(i), base + "/api/rooms/" + pin + "/events", playerSseLines.get(i));
                waitForLineContaining(playerSseLines.get(i), "\"phase\":\"LOBBY\"");
            }

            postForm(hostClient, base + "/host/rooms/" + pin + "/start", "_csrf=" + enc(freshCsrf));
            waitForLineContaining(playerSseLines.get(0), "\"currentQuestionIndex\":0");
            for (String line : playerSseLines.get(0)) {
                if (line.contains("\"phase\":\"QUESTION\"")) {
                    assertFalse(line.contains("correctOptionIndices"));
                    assertFalse(line.contains("isCorrect"));
                }
            }

            postForm(hostClient, base + "/host/rooms/" + pin + "/pause", "_csrf=" + enc(freshCsrf));
            waitForLineContaining(playerSseLines.get(0), "\"paused\":true");
            HttpResponse<String> pausedSubmit = postForm(
                players.get(0),
                base + "/api/play/" + pin + "/answer",
                "questionIndex=0&selected=0"
            );
            assertEquals(400, pausedSubmit.statusCode());

            postForm(hostClient, base + "/host/rooms/" + pin + "/resume", "_csrf=" + enc(freshCsrf));
            waitForLineContaining(playerSseLines.get(0), "\"paused\":false");

            submitPlayerAnswer(players.get(0), base, pin, 0, "0");
            submitPlayerAnswer(players.get(1), base, pin, 0, "0");
            submitPlayerAnswer(players.get(2), base, pin, 0, "1");
            waitForLineContaining(hostSseLines, "\"phase\":\"REVEAL\"");
            waitForLineContaining(playerSseLines.get(0), "\"phase\":\"REVEAL\"");
            assertTrue(playerSseLines.get(0).stream()
                .filter(l -> l.contains("\"phase\":\"REVEAL\""))
                .allMatch(l -> l.contains("\"topLeaderboard\":[]")));

            postForm(hostClient, base + "/host/rooms/" + pin + "/next", "_csrf=" + enc(freshCsrf));
            waitForLineContaining(playerSseLines.get(0), "\"currentQuestionIndex\":1");

            submitPlayerAnswer(players.get(0), base, pin, 1, "1");
            submitPlayerAnswer(players.get(1), base, pin, 1, "0");
            submitPlayerAnswer(players.get(2), base, pin, 1, "1");

            postForm(hostClient, base + "/host/rooms/" + pin + "/next", "_csrf=" + enc(freshCsrf));
            waitForLineContaining(playerSseLines.get(0), "\"currentQuestionIndex\":2");

            submitPlayerAnswer(players.get(0), base, pin, 2, "0,2");
            submitPlayerAnswer(players.get(1), base, pin, 2, "0");
            submitPlayerAnswer(players.get(2), base, pin, 2, "0,2");

            postForm(hostClient, base + "/host/rooms/" + pin + "/next", "_csrf=" + enc(freshCsrf));
            waitForLineContaining(hostSseLines, "\"phase\":\"FINISHED\"");
            waitForLineContaining(playerSseLines.get(0), "\"phase\":\"FINISHED\"");

            HttpResponse<String> reportsResp = hostClient.send(
                HttpRequest.newBuilder(URI.create(base + "/host/reports")).GET().build(),
                HttpResponse.BodyHandlers.ofString()
            );
            assertEquals(200, reportsResp.statusCode());
            assertTrue(reportsResp.body().contains("Đề E2E Tổng Hợp"));
            String sessionId = extractFirst(REPORT_DETAIL_PATTERN, reportsResp.body());

            HttpResponse<String> detailResp = hostClient.send(
                HttpRequest.newBuilder(URI.create(base + "/host/reports/" + sessionId)).GET().build(),
                HttpResponse.BodyHandlers.ofString()
            );
            assertEquals(200, detailResp.statusCode());
            assertTrue(detailResp.body().contains("An"));
            assertTrue(detailResp.body().contains("Bình"));
            assertTrue(detailResp.body().contains("Chi"));

            HttpResponse<String> csvResp = hostClient.send(
                HttpRequest.newBuilder(URI.create(base + "/host/reports/" + sessionId + "/export.csv")).GET().build(),
                HttpResponse.BodyHandlers.ofString()
            );
            assertEquals(200, csvResp.statusCode());
            assertTrue(csvResp.body().startsWith("\uFEFF"));
            assertTrue(csvResp.body().contains("Đề E2E Tổng Hợp"));
            assertTrue(csvResp.body().contains("Bình"));
            ssePool.shutdownNow();
        }
    }

    @Test
    @Timeout(30)
    void deliversRealTimeUpdatesViaAsyncLongPollingStateEndpoint(@TempDir Path dir) throws Exception {
        try (JarQuizServer server = JarQuizServer.start(0, dir.resolve("longpoll.db"))) {
            String base = "http://localhost:" + server.getPort();
            HttpClient hostClient = newCookieClient();
            HttpClient playerClient = newCookieClient();

            HttpResponse<String> missingEvents = hostClient.send(
                HttpRequest.newBuilder(URI.create(base + "/api/rooms//events")).GET().build(),
                HttpResponse.BodyHandlers.ofString()
            );
            assertEquals(404, missingEvents.statusCode());

            HttpResponse<String> missingState = hostClient.send(
                HttpRequest.newBuilder(URI.create(base + "/api/rooms//state")).GET().build(),
                HttpResponse.BodyHandlers.ofString()
            );
            assertEquals(404, missingState.statusCode());

            HttpResponse<String> dash = postForm(hostClient, base + "/login", "username=host&password=host123");
            String csrf = extractFirst(CSRF_PATTERN, dash.body());

            HttpResponse<String> roomPage = postForm(hostClient, base + "/host/rooms/create",
                "_csrf=" + enc(csrf) + "&quizId=1&maxPlayers=20&revealDurationSec=4");
            assertEquals(200, roomPage.statusCode());
            String pin = roomPage.uri().getPath().substring("/host/rooms/".length());

            Pattern versionPattern = Pattern.compile("\"version\":(\\d+)");
            HttpResponse<String> hostInit = hostClient.send(
                HttpRequest.newBuilder(URI.create(base + "/api/rooms/" + pin + "/state?role=host")).GET().build(),
                HttpResponse.BodyHandlers.ofString()
            );
            assertEquals(200, hostInit.statusCode());
            assertTrue(hostInit.body().contains("\"phase\":\"LOBBY\""));
            long v1 = Long.parseLong(extractFirst(versionPattern, hostInit.body()));

            CompletableFuture<HttpResponse<String>> hostWaitJoin = hostClient.sendAsync(
                HttpRequest.newBuilder(URI.create(base + "/api/rooms/" + pin + "/state?role=host&since=" + v1)).GET().build(),
                HttpResponse.BodyHandlers.ofString()
            );
            Thread.sleep(100);

            HttpResponse<String> joinResp = postForm(playerClient, base + "/play/join",
                "pin=" + pin + "&nickname=" + enc("LongPollPlayer"));
            assertEquals(200, joinResp.statusCode());

            HttpResponse<String> hostAfterJoin = hostWaitJoin.get(5, TimeUnit.SECONDS);
            assertEquals(200, hostAfterJoin.statusCode());
            assertTrue(hostAfterJoin.body().contains("LongPollPlayer"));
            assertTrue(hostAfterJoin.body().contains("\"activePlayerCount\":1"));
            long v2 = Long.parseLong(extractFirst(versionPattern, hostAfterJoin.body()));
            assertTrue(v2 > v1);

            HttpResponse<String> playerInit = playerClient.send(
                HttpRequest.newBuilder(URI.create(base + "/api/rooms/" + pin + "/state")).GET().build(),
                HttpResponse.BodyHandlers.ofString()
            );
            assertEquals(200, playerInit.statusCode());
            long pv = Long.parseLong(extractFirst(versionPattern, playerInit.body()));

            CompletableFuture<HttpResponse<String>> playerWaitStart = playerClient.sendAsync(
                HttpRequest.newBuilder(URI.create(base + "/api/rooms/" + pin + "/state?since=" + pv)).GET().build(),
                HttpResponse.BodyHandlers.ofString()
            );
            Thread.sleep(100);

            postForm(hostClient, base + "/host/rooms/" + pin + "/start", "_csrf=" + enc(csrf));
            HttpResponse<String> playerStarted = playerWaitStart.get(5, TimeUnit.SECONDS);
            assertEquals(200, playerStarted.statusCode());
            assertTrue(playerStarted.body().contains("\"phase\":\"QUESTION\""));
            assertTrue(playerStarted.body().contains("\"currentQuestionIndex\":0"));
            assertFalse(playerStarted.body().contains("correctOptionIndices"));
            long pv2 = Long.parseLong(extractFirst(versionPattern, playerStarted.body()));

            CompletableFuture<HttpResponse<String>> playerWaitKick = playerClient.sendAsync(
                HttpRequest.newBuilder(URI.create(base + "/api/rooms/" + pin + "/state?since=" + pv2)).GET().build(),
                HttpResponse.BodyHandlers.ofString()
            );
            Thread.sleep(100);

            postForm(hostClient, base + "/host/rooms/" + pin + "/kick", "_csrf=" + enc(csrf) + "&playerId=p_1");
            HttpResponse<String> playerKicked = playerWaitKick.get(5, TimeUnit.SECONDS);
            assertEquals(200, playerKicked.statusCode());
            assertTrue(playerKicked.body().contains("\"event\":\"kicked\""));
        }
    }

    private static HttpClient newCookieClient() {
        return HttpClient.newBuilder()
            .cookieHandler(new CookieManager())
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();
    }

    private static HttpResponse<String> postForm(HttpClient client, String url, String body) throws Exception {
        return client.send(
            HttpRequest.newBuilder(URI.create(url))
                .header("Content-Type", "application/x-www-form-urlencoded;charset=UTF-8")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build(),
            HttpResponse.BodyHandlers.ofString()
        );
    }

    private static void submitPlayerAnswer(HttpClient client, String base, String pin, int qIdx, String selected) throws Exception {
        HttpResponse<String> resp = postForm(
            client,
            base + "/api/play/" + pin + "/answer",
            "questionIndex=" + qIdx + "&selected=" + enc(selected)
        );
        assertEquals(200, resp.statusCode());
        assertTrue(resp.body().contains("\"accepted\":true"));
    }

    private static void startSseListener(ExecutorService pool, HttpClient client, String url, List<String> lines) {
        pool.submit(() -> {
            try {
                HttpResponse<Stream<String>> resp = client.send(
                    HttpRequest.newBuilder(URI.create(url)).GET().build(),
                    HttpResponse.BodyHandlers.ofLines()
                );
                resp.body().forEach(lines::add);
            } catch (Exception ignored) {
            }
        });
    }

    private static void waitForLineContaining(List<String> lines, String needle) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 8000;
        while (System.currentTimeMillis() < deadline) {
            for (String line : lines) {
                if (line.contains(needle)) {
                    return;
                }
            }
            Thread.sleep(30);
        }
        throw new AssertionError("Timed out waiting for SSE line containing: " + needle + "; got=" + lines);
    }

    private static String extractFirst(Pattern pattern, String text) {
        Matcher m = pattern.matcher(text);
        assertTrue(m.find(), "Missing pattern " + pattern);
        return m.group(1);
    }

    private static String enc(String val) {
        return URLEncoder.encode(val, StandardCharsets.UTF_8);
    }
}
