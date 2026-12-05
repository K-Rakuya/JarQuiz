package com.jarquiz.live;

import com.jarquiz.live.HostRoomState.HostQuestionView;
import com.jarquiz.live.LiveException.Code;
import com.jarquiz.live.PlayerRoomState.PlayerQuestionView;
import com.jarquiz.quiz.QuestionType;
import com.jarquiz.report.CompletedAnswerData;
import com.jarquiz.report.CompletedPlayerData;
import com.jarquiz.report.CompletedRoomData;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.atomic.AtomicBoolean;

final class LiveRoom {
    final Object lock = new Object();
    final String pin;
    final Long quizId;
    final long hostId;
    final String quizTitle;
    final RoomSettings settings;
    final List<PreparedQuestion> questions;

    final List<RoomPlayer> players = new ArrayList<>();
    final Map<String, RoomPlayer> playersById = new HashMap<>();
    final Map<String, RoomPlayer> playersByToken = new HashMap<>();
    final Map<String, PendingSubmission> currentSubmissions = new LinkedHashMap<>();
    final Map<String, List<Integer>> lastRevealedSelectionByPlayerId = new HashMap<>();
    final List<CompletedAnswerData> completedAnswers = new ArrayList<>();

    final CopyOnWriteArrayList<EventSink> hostSinks = new CopyOnWriteArrayList<>();
    final Map<String, CopyOnWriteArrayList<EventSink>> playerSinksById = new HashMap<>();
    final AtomicBoolean archived = new AtomicBoolean(false);

    RoomPhase phase = RoomPhase.LOBBY;
    boolean locked;
    boolean paused;
    int nextJoinOrder = 1;
    int currentQuestionIndex = -1;
    int questionsRevealedCount = 0;
    long phaseEpoch = 0;
    long stateVersion = 1;
    long questionStartedAtMs = 0;
    long phaseEndsAtMs = 0;
    long phaseDurationMs = 0;
    long pausedRemainingMs = 0;
    int[] lastOptionCounts = new int[0];
    ScheduledFuture<?> phaseTimer;
    Instant startedAt;
    Instant finishedAt;
    Instant lastActivityAt;

    LiveRoom(
        String pin,
        Long quizId,
        long hostId,
        String quizTitle,
        RoomSettings settings,
        List<PreparedQuestion> questions,
        Instant createdAt
    ) {
        this.pin = pin;
        this.quizId = quizId;
        this.hostId = hostId;
        this.quizTitle = quizTitle;
        this.settings = settings;
        this.questions = List.copyOf(questions);
        this.lastActivityAt = createdAt;
    }

    void requireHost(long actorHostId) {
        if (this.hostId != actorHostId) {
            throw new LiveException(Code.UNAUTHORIZED, "Bạn không có quyền điều khiển phòng này");
        }
    }

    boolean hasNickname(String candidate) {
        String lower = candidate.toLowerCase(Locale.ROOT);
        for (RoomPlayer p : players) {
            if (!p.kicked && p.nickname.toLowerCase(Locale.ROOT).equals(lower)) {
                return true;
            }
        }
        return false;
    }

    int activePlayerCount() {
        int count = 0;
        for (RoomPlayer p : players) {
            if (!p.kicked) {
                count++;
            }
        }
        return count;
    }

    List<RoomPlayer> rankedPlayers() {
        List<RoomPlayer> active = new ArrayList<>();
        for (RoomPlayer p : players) {
            if (!p.kicked) {
                active.add(p);
            }
        }
        active.sort(ScoringCalculator.RANK_COMPARATOR);
        return active;
    }

    List<LeaderboardEntry> buildLeaderboard(int limit) {
        List<RoomPlayer> ranked = rankedPlayers();
        int size = limit > 0 ? Math.min(limit, ranked.size()) : ranked.size();
        List<LeaderboardEntry> entries = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            RoomPlayer p = ranked.get(i);
            entries.add(new LeaderboardEntry(
                i + 1,
                p.id,
                p.nickname,
                p.score,
                p.streak,
                p.correctCount,
                p.correctResponseMs
            ));
        }
        return entries;
    }

    HostRoomState toHostState(long nowMs) {
        HostQuestionView qView = null;
        if (currentQuestionIndex >= 0 && currentQuestionIndex < questions.size() && phase != RoomPhase.FINISHED) {
            PreparedQuestion q = questions.get(currentQuestionIndex);
            List<Integer> correct = phase == RoomPhase.QUESTION ? List.of() : q.correctIndicesList;
            List<Integer> counts = new ArrayList<>(lastOptionCounts.length);
            for (int c : lastOptionCounts) {
                counts.add(c);
            }
            qView = new HostQuestionView(
                q.index, q.type, q.prompt, q.timeLimitSec, q.basePoints,
                q.optionLabels, correct, counts
            );
        }
        List<LeaderboardEntry> playerEntries = switch (phase) {
            case LOBBY -> buildLobbyList();
            case FINISHED -> buildLeaderboard(0);
            case QUESTION, REVEAL -> List.of();
        };
        return new HostRoomState(
            pin,
            quizTitle,
            phase,
            locked,
            paused,
            settings,
            currentQuestionIndex,
            questions.size(),
            nowMs,
            phaseEndsAtMs,
            phaseDurationMs,
            pausedRemainingMs,
            currentSubmissions.size(),
            activePlayerCount(),
            qView,
            playerEntries
        );
    }

    PlayerRoomState toPlayerState(RoomPlayer player, long nowMs) {
        List<RoomPlayer> ranked = rankedPlayers();
        int rank = 1;
        for (int i = 0; i < ranked.size(); i++) {
            if (ranked.get(i).id.equals(player.id)) {
                rank = i + 1;
                break;
            }
        }
        PlayerQuestionView qView = null;
        if (currentQuestionIndex >= 0 && currentQuestionIndex < questions.size() && phase != RoomPhase.FINISHED) {
            PreparedQuestion q = questions.get(currentQuestionIndex);
            List<Integer> correct = phase == RoomPhase.QUESTION ? List.of() : q.correctIndicesList;
            List<Integer> selected = phase == RoomPhase.QUESTION
                ? List.of()
                : lastRevealedSelectionByPlayerId.getOrDefault(player.id, List.of());
            qView = new PlayerQuestionView(
                q.index, q.type, q.prompt, q.timeLimitSec, q.basePoints,
                q.optionLabels, correct, selected
            );
        }
        List<LeaderboardEntry> topBoard = phase == RoomPhase.FINISHED
            ? buildLeaderboard(10)
            : List.of();
        return new PlayerRoomState(
            pin,
            quizTitle,
            phase,
            paused,
            player.id,
            player.nickname,
            player.score,
            player.streak,
            rank,
            ranked.size(),
            currentQuestionIndex,
            questions.size(),
            nowMs,
            phaseEndsAtMs,
            phaseDurationMs,
            pausedRemainingMs,
            player.submittedQuestionIndex == currentQuestionIndex,
            player.lastCorrect,
            player.lastPointsAwarded,
            qView,
            topBoard
        );
    }

    void openQuestionLocked(int index, Instant now) {
        cancelTimerLocked();
        this.paused = false;
        this.pausedRemainingMs = 0;
        this.currentQuestionIndex = index;
        this.phaseEpoch++;
        this.phase = RoomPhase.QUESTION;
        this.questionStartedAtMs = now.toEpochMilli();
        PreparedQuestion q = questions.get(index);
        this.phaseDurationMs = q.timeLimitMs;
        this.phaseEndsAtMs = this.questionStartedAtMs + q.timeLimitMs;
        this.currentSubmissions.clear();
        this.lastRevealedSelectionByPlayerId.clear();
        this.lastOptionCounts = new int[q.optionLabels.size()];
        for (RoomPlayer p : players) {
            p.lastCorrect = false;
            p.lastPointsAwarded = 0;
        }
        this.lastActivityAt = now;
    }

    void revealCurrentQuestionLocked(Instant now) {
        cancelTimerLocked();
        this.paused = false;
        this.pausedRemainingMs = 0;
        PreparedQuestion q = questions.get(currentQuestionIndex);
        this.phaseEpoch++;
        this.phase = RoomPhase.REVEAL;
        this.phaseDurationMs = settings.revealDurationSec() * 1000L;
        this.phaseEndsAtMs = now.toEpochMilli() + this.phaseDurationMs;
        this.questionsRevealedCount = Math.max(this.questionsRevealedCount, currentQuestionIndex + 1);
        this.lastRevealedSelectionByPlayerId.clear();
        int[] counts = new int[q.optionLabels.size()];

        for (RoomPlayer player : players) {
            if (player.kicked) {
                continue;
            }
            PendingSubmission sub = currentSubmissions.get(player.id);
            if (sub == null) {
                player.streak = 0;
                player.lastCorrect = false;
                player.lastPointsAwarded = 0;
                completedAnswers.add(new CompletedAnswerData(
                    q.index, q.prompt, player.nickname, "", false, q.timeLimitMs, 0
                ));
            } else {
                Set<Integer> selectedSet = new LinkedHashSet<>(sub.selectedIndices());
                for (int idx : selectedSet) {
                    counts[idx]++;
                }
                boolean correct = ScoringCalculator.isCorrect(q.type, q.correctIndices, selectedSet);
                int points = 0;
                if (correct) {
                    player.streak++;
                    player.maxStreak = Math.max(player.maxStreak, player.streak);
                    player.correctCount++;
                    player.correctResponseMs += sub.responseMs();
                    points = ScoringCalculator.calculatePoints(q.basePoints, q.timeLimitMs, sub.responseMs(), player.streak);
                    player.score += points;
                } else {
                    player.streak = 0;
                }
                player.lastCorrect = correct;
                player.lastPointsAwarded = points;
                lastRevealedSelectionByPlayerId.put(player.id, sub.selectedIndices());
                completedAnswers.add(new CompletedAnswerData(
                    q.index, q.prompt, player.nickname, joinIndices(sub.selectedIndices()), correct, sub.responseMs(), points
                ));
            }
        }
        this.lastOptionCounts = counts;
        this.lastActivityAt = now;
    }

    void pauseLocked(Instant now) {
        if ((phase != RoomPhase.QUESTION && phase != RoomPhase.REVEAL) || paused) {
            throw new LiveException(Code.INVALID_STATE, "Chỉ có thể tạm dừng khi câu hỏi hoặc đáp án đang chạy");
        }
        cancelTimerLocked();
        this.phaseEpoch++;
        this.paused = true;
        this.pausedRemainingMs = Math.max(200L, this.phaseEndsAtMs - now.toEpochMilli());
        this.lastActivityAt = now;
    }

    long resumeLocked(Instant now) {
        if ((phase != RoomPhase.QUESTION && phase != RoomPhase.REVEAL) || !paused) {
            throw new LiveException(Code.INVALID_STATE, "Phòng thi hiện không ở trạng thái tạm dừng");
        }
        long remainingMs = Math.max(200L, this.pausedRemainingMs);
        long nowMs = now.toEpochMilli();
        this.phaseEpoch++;
        this.paused = false;
        this.pausedRemainingMs = 0;
        this.phaseEndsAtMs = nowMs + remainingMs;
        if (phase == RoomPhase.QUESTION) {
            PreparedQuestion q = questions.get(currentQuestionIndex);
            this.questionStartedAtMs = this.phaseEndsAtMs - q.timeLimitMs;
        }
        this.lastActivityAt = now;
        return remainingMs;
    }

    CompletedRoomData finishRoomLocked(Instant now) {
        cancelTimerLocked();
        this.paused = false;
        this.pausedRemainingMs = 0;
        boolean shouldArchive = false;
        if (phase == RoomPhase.QUESTION) {
            revealCurrentQuestionLocked(now);
            shouldArchive = true;
        } else if (questionsRevealedCount > 0) {
            shouldArchive = true;
        }
        this.phase = RoomPhase.FINISHED;
        this.finishedAt = now;
        this.lastActivityAt = now;
        this.phaseEndsAtMs = now.toEpochMilli();
        this.phaseDurationMs = 0;

        if (!shouldArchive || !archived.compareAndSet(false, true)) {
            return null;
        }
        List<RoomPlayer> ranked = rankedPlayers();
        List<CompletedPlayerData> playerData = new ArrayList<>(ranked.size());
        for (int i = 0; i < ranked.size(); i++) {
            RoomPlayer p = ranked.get(i);
            playerData.add(new CompletedPlayerData(
                p.nickname, i + 1, p.score, p.correctCount, p.correctResponseMs, p.maxStreak
            ));
        }
        Instant effectiveStart = startedAt != null ? startedAt : now;
        return new CompletedRoomData(
            quizId,
            hostId,
            quizTitle,
            pin,
            questionsRevealedCount,
            effectiveStart,
            now,
            playerData,
            List.copyOf(completedAnswers)
        );
    }

    List<OutboundEvent> snapshotOutboundEvents(String eventName, long nowMs) {
        long version = ++this.stateVersion;
        List<OutboundEvent> outbound = new ArrayList<>();
        if (!hostSinks.isEmpty()) {
            String hostJson = RoomJsonSerializer.serializeHostState(toHostState(nowMs));
            for (EventSink sink : hostSinks) {
                outbound.add(new OutboundEvent(sink, eventName, version, hostJson, null));
            }
        }
        for (RoomPlayer player : players) {
            if (player.kicked) {
                continue;
            }
            CopyOnWriteArrayList<EventSink> sinks = playerSinksById.get(player.id);
            if (sinks == null || sinks.isEmpty()) {
                continue;
            }
            String playerJson = RoomJsonSerializer.serializePlayerState(toPlayerState(player, nowMs));
            for (EventSink sink : sinks) {
                outbound.add(new OutboundEvent(sink, eventName, version, playerJson, player.id));
            }
        }
        return outbound;
    }

    void cancelTimerLocked() {
        if (phaseTimer != null) {
            phaseTimer.cancel(false);
            phaseTimer = null;
        }
    }

    void removeDeadSink(OutboundEvent event) {
        if (event.playerId() == null) {
            hostSinks.remove(event.sink());
        } else {
            CopyOnWriteArrayList<EventSink> list = playerSinksById.get(event.playerId());
            if (list != null) {
                list.remove(event.sink());
            }
        }
        try {
            event.sink().close();
        } catch (RuntimeException ignored) {
        }
    }

    static List<Integer> normalizeSelection(QuestionType type, int optionCount, List<Integer> raw) {
        if (raw == null || raw.isEmpty()) {
            throw new LiveException(Code.INVALID_ANSWER, "Vui lòng chọn ít nhất một đáp án");
        }
        Set<Integer> unique = new LinkedHashSet<>();
        for (Integer idx : raw) {
            if (idx == null || idx < 0 || idx >= optionCount) {
                throw new LiveException(Code.INVALID_ANSWER, "Chỉ số đáp án không hợp lệ");
            }
            unique.add(idx);
        }
        if ((type == QuestionType.SINGLE_CHOICE || type == QuestionType.TRUE_FALSE) && unique.size() != 1) {
            throw new LiveException(Code.INVALID_ANSWER, "Câu hỏi này chỉ được chọn 1 đáp án");
        }
        List<Integer> sorted = new ArrayList<>(unique);
        Collections.sort(sorted);
        return List.copyOf(sorted);
    }

    private List<LeaderboardEntry> buildLobbyList() {
        List<LeaderboardEntry> list = new ArrayList<>();
        int rank = 1;
        for (RoomPlayer p : players) {
            if (!p.kicked) {
                list.add(new LeaderboardEntry(rank++, p.id, p.nickname, p.score, p.streak, p.correctCount, p.correctResponseMs));
            }
        }
        return list;
    }

    private static String joinIndices(List<Integer> indices) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < indices.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(indices.get(i));
        }
        return sb.toString();
    }

    record PendingSubmission(String playerId, List<Integer> selectedIndices, long responseMs) {
    }

    record OutboundEvent(EventSink sink, String eventName, long version, String json, String playerId) {
    }
}
