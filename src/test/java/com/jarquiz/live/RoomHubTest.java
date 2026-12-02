package com.jarquiz.live;

import com.jarquiz.quiz.Question;
import com.jarquiz.quiz.QuestionOption;
import com.jarquiz.quiz.QuestionType;
import com.jarquiz.quiz.Quiz;
import com.jarquiz.report.CompletedRoomData;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RoomHubTest {
    private static Quiz sampleThreeQuestionQuiz() {
        Instant now = Instant.parse("2026-11-25T10:00:00Z");
        return new Quiz(
            1L, 10L, "Quiz Live Test", "", now, now,
            List.of(
                new Question(1L, 0, QuestionType.SINGLE_CHOICE, "Q1", 10, 1000, List.of(
                    new QuestionOption(1L, 0, "Đúng A", true),
                    new QuestionOption(2L, 1, "Sai B", false)
                )),
                new Question(2L, 1, QuestionType.TRUE_FALSE, "Q2", 10, 1000, List.of(
                    new QuestionOption(3L, 0, "Đúng", false),
                    new QuestionOption(4L, 1, "Sai", true)
                )),
                new Question(3L, 2, QuestionType.MULTI_SELECT, "Q3", 10, 1000, List.of(
                    new QuestionOption(5L, 0, "A", true),
                    new QuestionOption(6L, 1, "B", false),
                    new QuestionOption(7L, 2, "C", true)
                ))
            )
        );
    }

    @Test
    void runsFullLifecycleWithScoringStreakTieBreakAndAllQuestionTypes() {
        MutableClock clock = new MutableClock(Instant.parse("2026-11-25T10:00:00Z"));
        AtomicReference<CompletedRoomData> archived = new AtomicReference<>();
        try (RoomHub hub = new RoomHub(clock, archived::set)) {
            Quiz quiz = sampleThreeQuestionQuiz();
            RoomCreated created = hub.createRoom(10L, quiz, RoomSettings.DEFAULT);

            JoinResult an = hub.join(created.pin(), "An");
            JoinResult binh = hub.join(created.pin(), "Bình");
            JoinResult chi = hub.join(created.pin(), "Chi");

            hub.startGame(created.pin(), 10L);

            // Q1: An answers at 2s (900), Binh at 4s (800), Chi wrong at 1s (0)
            clock.advance(Duration.ofSeconds(2));
            assertFalse(hub.submitAnswer(created.pin(), an.playerToken(), 0, List.of(0)).revealed());
            clock.advance(Duration.ofSeconds(2));
            assertFalse(hub.submitAnswer(created.pin(), binh.playerToken(), 0, List.of(0)).revealed());
            assertTrue(hub.submitAnswer(created.pin(), chi.playerToken(), 0, List.of(1)).revealed());

            HostRoomState q1Reveal = hub.getHostState(created.pin(), 10L).orElseThrow();
            assertEquals(RoomPhase.REVEAL, q1Reveal.phase());
            assertTrue(q1Reveal.players().isEmpty());
            assertEquals(List.of(2, 1), q1Reveal.currentQuestion().optionCounts());
            PlayerRoomState anQ1 = hub.reconnect(created.pin(), an.playerToken()).orElseThrow();
            assertEquals(900, anQ1.score());
            assertTrue(anQ1.topLeaderboard().isEmpty());

            // Q2: continuous advance directly from REVEAL -> QUESTION(1)
            hub.nextStep(created.pin(), 10L);
            assertEquals(RoomPhase.QUESTION, hub.getHostState(created.pin(), 10L).orElseThrow().phase());
            clock.advance(Duration.ofSeconds(1));
            hub.submitAnswer(created.pin(), chi.playerToken(), 1, List.of(1));
            clock.advance(Duration.ofSeconds(1));
            hub.submitAnswer(created.pin(), an.playerToken(), 1, List.of(1));
            hub.revealNow(created.pin(), 10L);

            hub.nextStep(created.pin(), 10L);

            // Q3 MULTI_SELECT: Chi answers [0,2] at 0s (1000 + 100 = 1100), An answers partial [0] (wrong -> 0), Binh wrong
            hub.submitAnswer(created.pin(), chi.playerToken(), 2, List.of(0, 2));
            hub.submitAnswer(created.pin(), an.playerToken(), 2, List.of(0));
            assertTrue(hub.submitAnswer(created.pin(), binh.playerToken(), 2, List.of(1)).revealed());

            // Last question REVEAL -> nextStep goes directly to FINISHED and exposes final ranking
            hub.nextStep(created.pin(), 10L);
            HostRoomState finalState = hub.getHostState(created.pin(), 10L).orElseThrow();
            assertEquals(RoomPhase.FINISHED, finalState.phase());
            assertEquals(3, finalState.players().size());
            assertEquals(3, hub.reconnect(created.pin(), chi.playerToken()).orElseThrow().topLeaderboard().size());
            assertNotNull(archived.get());
            assertEquals(3, archived.get().totalQuestions());
            assertEquals(9, archived.get().answers().size());
            assertEquals("Chi", archived.get().players().get(0).nickname());
            assertEquals(2050, archived.get().players().get(0).totalScore());
            assertEquals("An", archived.get().players().get(1).nickname());
            assertEquals(1900, archived.get().players().get(1).totalScore());
        }
    }

    @Test
    void autoAdvancesThroughRevealToNextQuestionAndFinalRanking() throws Exception {
        Clock systemClock = Clock.systemUTC();
        Instant now = Instant.now();
        Quiz twoQuestions = new Quiz(
            1L, 10L, "Auto Flow", "", now, now,
            List.of(
                new Question(1L, 0, QuestionType.TRUE_FALSE, "Q1?", 1, 1000, List.of(
                    new QuestionOption(1L, 0, "Đúng", true),
                    new QuestionOption(2L, 1, "Sai", false)
                )),
                new Question(2L, 1, QuestionType.TRUE_FALSE, "Q2?", 1, 1000, List.of(
                    new QuestionOption(3L, 0, "Đúng", false),
                    new QuestionOption(4L, 1, "Sai", true)
                ))
            )
        );
        AtomicReference<CompletedRoomData> archived = new AtomicReference<>();
        RoomSettings settings = new RoomSettings(false, false, 10, false, 1);
        try (RoomHub hub = new RoomHub(systemClock, archived::set)) {
            RoomCreated created = hub.createRoom(10L, twoQuestions, settings);
            hub.join(created.pin(), "An");
            hub.startGame(created.pin(), 10L);

            long deadline = System.currentTimeMillis() + 8000;
            while (System.currentTimeMillis() < deadline) {
                HostRoomState state = hub.getHostState(created.pin(), 10L).orElseThrow();
                if (state.phase() == RoomPhase.FINISHED) {
                    break;
                }
                Thread.sleep(50);
            }
            HostRoomState finalState = hub.getHostState(created.pin(), 10L).orElseThrow();
            assertEquals(RoomPhase.FINISHED, finalState.phase());
            assertNotNull(archived.get());
            assertEquals(2, archived.get().totalQuestions());
        }
    }

    @Test
    void pausesAndResumesQuestionAndRevealWithoutPenalizingSpeedScore() {
        MutableClock clock = new MutableClock(Instant.parse("2026-11-25T10:00:00Z"));
        try (RoomHub hub = new RoomHub(clock, data -> {})) {
            RoomSettings settings = new RoomSettings(false, false, 10, false, 4);
            RoomCreated created = hub.createRoom(10L, sampleThreeQuestionQuiz(), settings);
            JoinResult an = hub.join(created.pin(), "An");
            JoinResult binh = hub.join(created.pin(), "Bình");

            hub.startGame(created.pin(), 10L);
            clock.advance(Duration.ofSeconds(2));
            hub.pauseRoom(created.pin(), 10L);

            HostRoomState pausedQ = hub.getHostState(created.pin(), 10L).orElseThrow();
            assertTrue(pausedQ.paused());
            assertEquals(8000L, pausedQ.pausedRemainingMs());
            assertThrows(LiveException.class, () -> hub.submitAnswer(created.pin(), an.playerToken(), 0, List.of(0)));

            // Pausing for 30 seconds must not reduce speed score when resumed
            clock.advance(Duration.ofSeconds(30));
            hub.resumeRoom(created.pin(), 10L);

            HostRoomState resumedQ = hub.getHostState(created.pin(), 10L).orElseThrow();
            assertFalse(resumedQ.paused());

            hub.submitAnswer(created.pin(), an.playerToken(), 0, List.of(0));
            assertTrue(hub.submitAnswer(created.pin(), binh.playerToken(), 0, List.of(1)).revealed());
            assertEquals(900, hub.reconnect(created.pin(), an.playerToken()).orElseThrow().score());

            clock.advance(Duration.ofSeconds(1));
            hub.pauseRoom(created.pin(), 10L);
            HostRoomState pausedReveal = hub.getHostState(created.pin(), 10L).orElseThrow();
            assertEquals(RoomPhase.REVEAL, pausedReveal.phase());
            assertTrue(pausedReveal.paused());
            assertEquals(3000L, pausedReveal.pausedRemainingMs());

            hub.resumeRoom(created.pin(), 10L);
            assertFalse(hub.getHostState(created.pin(), 10L).orElseThrow().paused());
        }
    }

    @Test
    void neverLeaksIsCorrectInQuestionPayloadAndRejectsInvalidSubmissions() {
        MutableClock clock = new MutableClock(Instant.parse("2026-11-25T10:00:00Z"));
        try (RoomHub hub = new RoomHub(clock, data -> {})) {
            RoomCreated created = hub.createRoom(10L, sampleThreeQuestionQuiz(), RoomSettings.DEFAULT);
            JoinResult an = hub.join(created.pin(), "An");
            JoinResult binh = hub.join(created.pin(), "Bình");

            RecordingSink playerSink = new RecordingSink();
            try (Subscription sub = hub.subscribePlayer(created.pin(), an.playerToken(), playerSink)) {
                hub.startGame(created.pin(), 10L);

                String latestPayload = playerSink.events.get(playerSink.events.size() - 1).payload();
                assertFalse(latestPayload.contains("correctOptionIndices"));
                assertFalse(latestPayload.contains("isCorrect"));

                hub.submitAnswer(created.pin(), an.playerToken(), 0, List.of(0));
                assertThrows(LiveException.class, () -> hub.submitAnswer(created.pin(), an.playerToken(), 0, List.of(0)));
                assertThrows(LiveException.class, () -> hub.submitAnswer(created.pin(), binh.playerToken(), 1, List.of(0)));

                clock.advance(Duration.ofSeconds(11));
                assertThrows(LiveException.class, () -> hub.submitAnswer(created.pin(), binh.playerToken(), 0, List.of(0)));
            }
        }
    }

    @Test
    void handlesTimerAutoRevealSafely() throws Exception {
        Clock systemClock = Clock.systemUTC();
        Instant now = Instant.now();
        Quiz shortQuiz = new Quiz(
            1L, 10L, "Short Timer", "", now, now,
            List.of(new Question(1L, 0, QuestionType.TRUE_FALSE, "Nhanh?", 1, 1000, List.of(
                new QuestionOption(1L, 0, "Đúng", true),
                new QuestionOption(2L, 1, "Sai", false)
            )))
        );
        try (RoomHub hub = new RoomHub(systemClock, data -> {})) {
            RoomCreated created = hub.createRoom(10L, shortQuiz, RoomSettings.DEFAULT);
            hub.join(created.pin(), "An");
            hub.startGame(created.pin(), 10L);

            long deadline = System.currentTimeMillis() + 3000;
            while (System.currentTimeMillis() < deadline) {
                if (hub.getHostState(created.pin(), 10L).orElseThrow().phase() == RoomPhase.REVEAL) {
                    break;
                }
                Thread.sleep(50);
            }
            assertEquals(RoomPhase.REVEAL, hub.getHostState(created.pin(), 10L).orElseThrow().phase());
        }
    }

    @Test
    void supportsReconnectShuffleOptionsLockMaxPlayersAndAllowLateJoin() {
        MutableClock clock = new MutableClock(Instant.parse("2026-11-25T10:00:00Z"));
        try (RoomHub hub = new RoomHub(clock, data -> {})) {
            RoomSettings settings = new RoomSettings(false, true, 2, true);
            RoomCreated created = hub.createRoom(10L, sampleThreeQuestionQuiz(), settings);

            JoinResult an = hub.join(created.pin(), "An");
            hub.setLocked(created.pin(), 10L, true);
            assertThrows(LiveException.class, () -> hub.join(created.pin(), "Bình"));
            hub.setLocked(created.pin(), 10L, false);

            hub.startGame(created.pin(), 10L);
            JoinResult binh = hub.join(created.pin(), "Bình");
            assertThrows(LiveException.class, () -> hub.join(created.pin(), "Chi"));

            HostRoomState hostState = hub.getHostState(created.pin(), 10L).orElseThrow();
            PlayerRoomState reconnected = hub.reconnect(created.pin(), an.playerToken()).orElseThrow();
            assertEquals(hostState.currentQuestion().optionLabels(), reconnected.currentQuestion().optionLabels());

            assertFalse(hub.submitAnswer(created.pin(), binh.playerToken(), 0, List.of(0)).revealed());
            assertTrue(hub.submitAnswer(created.pin(), an.playerToken(), 0, List.of(0)).revealed());
            assertTrue(hub.reconnect(created.pin(), an.playerToken()).orElseThrow().alreadySubmitted());
        }
    }

    @Test
    void kickInvalidatesTokenTriggersAutoRevealAndExcludesFromArchive() {
        MutableClock clock = new MutableClock(Instant.parse("2026-11-25T10:00:00Z"));
        AtomicReference<CompletedRoomData> archived = new AtomicReference<>();
        try (RoomHub hub = new RoomHub(clock, archived::set)) {
            RoomCreated created = hub.createRoom(10L, sampleThreeQuestionQuiz(), RoomSettings.DEFAULT);
            JoinResult an = hub.join(created.pin(), "An");
            JoinResult troll = hub.join(created.pin(), "Troll");

            hub.startGame(created.pin(), 10L);
            hub.submitAnswer(created.pin(), an.playerToken(), 0, List.of(0));
            hub.kickPlayer(created.pin(), 10L, troll.playerId());

            assertEquals(RoomPhase.REVEAL, hub.getHostState(created.pin(), 10L).orElseThrow().phase());
            assertTrue(hub.reconnect(created.pin(), troll.playerToken()).isEmpty());
            assertThrows(LiveException.class, () -> hub.submitAnswer(created.pin(), troll.playerToken(), 0, List.of(0)));

            hub.endRoomEarly(created.pin(), 10L);
            CompletedRoomData data = archived.get();
            assertEquals(1, data.players().size());
            assertEquals("An", data.players().get(0).nickname());
            assertEquals(1, data.answers().size());
        }
    }

    @Test
    void earlyEndFromLobbySkipsArchiveWhileMidQuestionScoresAndArchives() {
        MutableClock clock = new MutableClock(Instant.parse("2026-11-25T10:00:00Z"));
        List<CompletedRoomData> results = new ArrayList<>();
        try (RoomHub hub = new RoomHub(clock, results::add)) {
            RoomCreated lobbyRoom = hub.createRoom(10L, sampleThreeQuestionQuiz(), RoomSettings.DEFAULT);
            hub.join(lobbyRoom.pin(), "An");
            hub.endRoomEarly(lobbyRoom.pin(), 10L);
            assertTrue(results.isEmpty());

            RoomCreated liveRoom = hub.createRoom(10L, sampleThreeQuestionQuiz(), RoomSettings.DEFAULT);
            JoinResult an = hub.join(liveRoom.pin(), "An");
            JoinResult binh = hub.join(liveRoom.pin(), "Bình");
            hub.startGame(liveRoom.pin(), 10L);
            clock.advance(Duration.ofSeconds(2));
            hub.submitAnswer(liveRoom.pin(), an.playerToken(), 0, List.of(0));

            hub.endRoomEarly(liveRoom.pin(), 10L);
            assertEquals(1, results.size());
            assertEquals(1, results.get(0).totalQuestions());
            assertEquals(2, results.get(0).answers().size());
            assertEquals(900, results.get(0).players().get(0).totalScore());
            assertEquals(0, results.get(0).players().get(1).totalScore());
        }
    }

    @Test
    void evictsFailingEventSinkWithoutBlockingOtherSubscribers() {
        MutableClock clock = new MutableClock(Instant.parse("2026-11-25T10:00:00Z"));
        try (RoomHub hub = new RoomHub(clock, data -> {})) {
            RoomCreated created = hub.createRoom(10L, sampleThreeQuestionQuiz(), RoomSettings.DEFAULT);
            RecordingSink brokenSink = new RecordingSink(true);
            RecordingSink healthySink = new RecordingSink(false);

            hub.subscribeHost(created.pin(), 10L, brokenSink);
            hub.subscribeHost(created.pin(), 10L, healthySink);

            assertFalse(brokenSink.isOpen());
            hub.join(created.pin(), "An");
            assertEquals(2, healthySink.events.size());
        }
    }

    @Test
    void cleansUpIdleActiveAndFinishedRooms() {
        MutableClock clock = new MutableClock(Instant.parse("2026-11-25T10:00:00Z"));
        List<CompletedRoomData> archived = new ArrayList<>();
        try (RoomHub hub = new RoomHub(clock, archived::add)) {
            RoomCreated activeRoom = hub.createRoom(10L, sampleThreeQuestionQuiz(), RoomSettings.DEFAULT);
            JoinResult an = hub.join(activeRoom.pin(), "An");
            hub.startGame(activeRoom.pin(), 10L);
            hub.submitAnswer(activeRoom.pin(), an.playerToken(), 0, List.of(0));

            RoomCreated finishedRoom = hub.createRoom(10L, sampleThreeQuestionQuiz(), RoomSettings.DEFAULT);
            hub.endRoomEarly(finishedRoom.pin(), 10L);

            clock.advance(Duration.ofMinutes(31));
            assertEquals(1, hub.cleanupIdleRooms());
            assertTrue(hub.getHostState(finishedRoom.pin(), 10L).isEmpty());
            assertTrue(hub.getHostState(activeRoom.pin(), 10L).isPresent());

            clock.advance(Duration.ofMinutes(30));
            assertEquals(1, hub.cleanupIdleRooms());
            assertTrue(hub.getHostState(activeRoom.pin(), 10L).isEmpty());
            assertEquals(1, archived.size());
        }
    }
}
