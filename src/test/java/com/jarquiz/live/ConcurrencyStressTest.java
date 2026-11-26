package com.jarquiz.live;

import com.jarquiz.account.AccountStore;
import com.jarquiz.account.HostAccount;
import com.jarquiz.quiz.Quiz;
import com.jarquiz.quiz.QuizDraft;
import com.jarquiz.quiz.QuizDraft.OptionDraft;
import com.jarquiz.quiz.QuizDraft.QuestionDraft;
import com.jarquiz.quiz.QuizLibrary;
import com.jarquiz.quiz.QuestionType;
import com.jarquiz.report.ReportArchive;
import com.jarquiz.report.SessionReportDetail;
import com.jarquiz.report.SessionReportSummary;
import com.jarquiz.storage.Database;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConcurrencyStressTest {
    @Test
    @Timeout(20)
    void runsThreeRoomsWithSixtyConcurrentPlayersAndPersistsReports(@TempDir Path dir) throws Exception {
        try (Database db = Database.open(dir.resolve("stress.db"))) {
            HostAccount host = new AccountStore(db).register("stress_host", "Stress Host", "secret123");
            QuizLibrary quizLibrary = new QuizLibrary(db);
            ReportArchive reportArchive = new ReportArchive(db);

            Quiz quiz = quizLibrary.save(host.id(), buildFiveQuestionQuiz());

            try (RoomHub hub = new RoomHub(Clock.systemUTC(), reportArchive::saveCompletedRoom);
                 ExecutorService playerPool = Executors.newFixedThreadPool(60);
                 ExecutorService readerPool = Executors.newFixedThreadPool(4)) {

                int roomCount = 3;
                int playersPerRoom = 20;
                List<String> pins = new ArrayList<>();
                List<List<String>> tokensPerRoom = new ArrayList<>();

                for (int r = 0; r < roomCount; r++) {
                    RoomCreated created = hub.createRoom(host.id(), quiz, new RoomSettings(false, false, 50, false));
                    pins.add(created.pin());
                    List<String> tokens = new ArrayList<>();
                    for (int p = 0; p < playersPerRoom; p++) {
                        JoinResult join = hub.join(created.pin(), "P_" + r + "_" + p);
                        tokens.add(join.playerToken());
                    }
                    tokensPerRoom.add(tokens);
                    hub.startGame(created.pin(), host.id());
                }

                AtomicBoolean keepReading = new AtomicBoolean(true);
                List<Future<?>> readerFutures = new ArrayList<>();
                for (int i = 0; i < 4; i++) {
                    readerFutures.add(readerPool.submit(() -> {
                        while (keepReading.get()) {
                            quizLibrary.listByHost(host.id());
                            reportArchive.listByHost(host.id());
                            Thread.onSpinWait();
                        }
                    }));
                }

                for (int q = 0; q < 5; q++) {
                    int qIdx = q;
                    CountDownLatch startWave = new CountDownLatch(1);
                    List<Future<?>> submitFutures = new ArrayList<>(60);

                    for (int r = 0; r < roomCount; r++) {
                        String pin = pins.get(r);
                        List<String> tokens = tokensPerRoom.get(r);
                        List<Integer> answer = answerForQuestion(qIdx);

                        for (int p = 0; p < playersPerRoom; p++) {
                            String token = tokens.get(p);
                            boolean answerCorrectly = (p % 2 == 0);
                            List<Integer> choice = answerCorrectly ? answer : List.of(1);
                            submitFutures.add(playerPool.submit(() -> {
                                startWave.await();
                                hub.submitAnswer(pin, token, qIdx, choice);
                                return null;
                            }));
                        }
                    }

                    startWave.countDown();
                    for (Future<?> f : submitFutures) {
                        f.get(10, TimeUnit.SECONDS);
                    }

                    for (String pin : pins) {
                        HostRoomState state = hub.getHostState(pin, host.id()).orElseThrow();
                        assertEquals(RoomPhase.REVEAL, state.phase());
                        hub.nextStep(pin, host.id());
                        if (qIdx < 4) {
                            assertEquals(RoomPhase.LEADERBOARD, hub.getHostState(pin, host.id()).orElseThrow().phase());
                            hub.nextStep(pin, host.id());
                        } else {
                            assertEquals(RoomPhase.FINISHED, hub.getHostState(pin, host.id()).orElseThrow().phase());
                        }
                    }
                }

                keepReading.set(false);
                for (Future<?> rf : readerFutures) {
                    rf.get(5, TimeUnit.SECONDS);
                }

                List<SessionReportSummary> reports = reportArchive.listByHost(host.id());
                assertEquals(3, reports.size());
                for (SessionReportSummary summary : reports) {
                    assertEquals(20, summary.playerCount());
                    assertEquals(5, summary.totalQuestions());
                    SessionReportDetail detail = reportArchive.findDetailForHost(summary.sessionId(), host.id()).orElseThrow();
                    assertEquals(20, detail.players().size());
                    assertEquals(5, detail.questionStats().size());
                    for (int i = 0; i < 5; i++) {
                        assertEquals(20, detail.questionStats().get(i).totalAnswers());
                        assertEquals(10, detail.questionStats().get(i).correctAnswers());
                    }
                    assertTrue(detail.players().get(0).totalScore() > 0);
                    assertEquals(0, detail.players().get(19).totalScore());
                }
            }
        }
    }

    private static List<Integer> answerForQuestion(int index) {
        return index == 4 ? List.of(0, 2) : List.of(0);
    }

    private static QuizDraft buildFiveQuestionQuiz() {
        List<OptionDraft> tf = List.of(new OptionDraft("Đúng", true), new OptionDraft("Sai", false));
        List<OptionDraft> sc = List.of(new OptionDraft("Đúng", true), new OptionDraft("Sai", false), new OptionDraft("Khác", false));
        List<OptionDraft> ms = List.of(new OptionDraft("A", true), new OptionDraft("B", false), new OptionDraft("C", true));
        return new QuizDraft(
            null,
            "Stress Quiz 5",
            "Kiểm thử đa luồng",
            List.of(
                new QuestionDraft(QuestionType.SINGLE_CHOICE, "Q1", 15, 1000, sc),
                new QuestionDraft(QuestionType.TRUE_FALSE, "Q2", 15, 1000, tf),
                new QuestionDraft(QuestionType.SINGLE_CHOICE, "Q3", 15, 1000, sc),
                new QuestionDraft(QuestionType.TRUE_FALSE, "Q4", 15, 1000, tf),
                new QuestionDraft(QuestionType.MULTI_SELECT, "Q5", 15, 1000, ms)
            )
        );
    }
}
