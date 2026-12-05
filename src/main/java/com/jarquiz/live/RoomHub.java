package com.jarquiz.live;

import com.jarquiz.live.LiveException.Code;
import com.jarquiz.live.LiveRoom.OutboundEvent;
import com.jarquiz.live.LiveRoom.PendingSubmission;
import com.jarquiz.quiz.Question;
import com.jarquiz.quiz.Quiz;
import com.jarquiz.report.CompletedRoomData;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public final class RoomHub implements AutoCloseable {
    private static final long ACTIVE_IDLE_MINUTES = 60;
    private static final long FINISHED_IDLE_MINUTES = 30;

    private final Clock clock;
    private final RoomCompletionListener onCompleted;
    private final ConcurrentHashMap<String, LiveRoom> rooms = new ConcurrentHashMap<>();
    private final PinGenerator pinGenerator = new PinGenerator();
    private final SecureRandom shuffleRandom = new SecureRandom();
    private final ScheduledExecutorService scheduler;

    public RoomHub(Clock clock, RoomCompletionListener onCompleted) {
        this.clock = clock;
        this.onCompleted = onCompleted;
        this.scheduler = Executors.newScheduledThreadPool(2, runnable -> {
            Thread t = new Thread(runnable, "jarquiz-live-timer");
            t.setDaemon(true);
            return t;
        });
        this.scheduler.scheduleAtFixedRate(this::cleanupSafely, 5, 5, TimeUnit.MINUTES);
    }

    public RoomCreated createRoom(long hostId, Quiz quiz, RoomSettings settings) {
        if (quiz == null || quiz.questions().isEmpty()) {
            throw new LiveException(Code.INVALID_STATE, "Bộ câu hỏi phải có ít nhất 1 câu");
        }
        RoomSettings effectiveSettings = settings == null ? RoomSettings.DEFAULT : settings;
        List<Question> sourceQuestions = new ArrayList<>(quiz.questions());
        if (effectiveSettings.shuffleQuestions() && sourceQuestions.size() > 1) {
            Collections.shuffle(sourceQuestions, shuffleRandom);
        }
        List<PreparedQuestion> prepared = new ArrayList<>(sourceQuestions.size());
        for (int i = 0; i < sourceQuestions.size(); i++) {
            prepared.add(PreparedQuestion.from(i, sourceQuestions.get(i), effectiveSettings.shuffleOptions(), shuffleRandom));
        }

        Instant now = clock.instant();
        LiveRoom room;
        while (true) {
            String pin = pinGenerator.nextUniquePin(rooms.keySet());
            LiveRoom candidate = new LiveRoom(pin, quiz.id(), hostId, quiz.title(), effectiveSettings, prepared, now);
            if (rooms.putIfAbsent(pin, candidate) == null) {
                room = candidate;
                break;
            }
        }
        return new RoomCreated(room.pin, room.toHostState(now.toEpochMilli()));
    }

    public JoinResult join(String pin, String nickname) {
        LiveRoom room = requireRoom(pin);
        String cleanNickname = normalizeNickname(nickname);
        PlayerRoomState state;
        String playerId;
        String token;
        List<OutboundEvent> outbound;

        synchronized (room.lock) {
            if (room.phase == RoomPhase.FINISHED) {
                throw new LiveException(Code.INVALID_STATE, "Phòng thi đã kết thúc");
            }
            if (room.locked) {
                throw new LiveException(Code.ROOM_LOCKED, "Phòng thi đang tạm khóa");
            }
            if (room.phase != RoomPhase.LOBBY && !room.settings.allowLateJoin()) {
                throw new LiveException(Code.INVALID_STATE, "Phòng thi đã bắt đầu và không cho vào giữa chừng");
            }
            if (room.activePlayerCount() >= room.settings.maxPlayers()) {
                throw new LiveException(Code.ROOM_FULL, "Phòng thi đã đủ sĩ số tối đa");
            }
            if (room.hasNickname(cleanNickname)) {
                throw new LiveException(Code.DUPLICATE_NICKNAME, "Biệt danh này đã có người sử dụng trong phòng");
            }

            playerId = "p_" + room.nextJoinOrder;
            token = pinGenerator.nextToken();
            RoomPlayer player = new RoomPlayer(playerId, token, cleanNickname, room.nextJoinOrder++);
            room.players.add(player);
            room.playersById.put(playerId, player);
            room.playersByToken.put(token, player);
            room.playerSinksById.put(playerId, new CopyOnWriteArrayList<>());

            Instant now = clock.instant();
            room.lastActivityAt = now;
            state = room.toPlayerState(player, now.toEpochMilli());
            outbound = room.snapshotOutboundEvents("snapshot", now.toEpochMilli());
        }

        deliverEvents(room, outbound);
        return new JoinResult(playerId, token, state);
    }

    public Optional<PlayerRoomState> reconnect(String pin, String playerToken) {
        if (pin == null || playerToken == null || playerToken.isBlank()) {
            return Optional.empty();
        }
        LiveRoom room = rooms.get(pin.trim());
        if (room == null) {
            return Optional.empty();
        }
        synchronized (room.lock) {
            RoomPlayer player = room.playersByToken.get(playerToken);
            if (player == null || player.kicked) {
                return Optional.empty();
            }
            return Optional.of(room.toPlayerState(player, clock.instant().toEpochMilli()));
        }
    }

    public Optional<HostRoomState> getHostState(String pin, long hostId) {
        LiveRoom room = rooms.get(pin == null ? "" : pin.trim());
        if (room == null) {
            return Optional.empty();
        }
        synchronized (room.lock) {
            if (room.hostId != hostId) {
                throw new LiveException(Code.UNAUTHORIZED, "Bạn không có quyền truy cập phòng này");
            }
            return Optional.of(room.toHostState(clock.instant().toEpochMilli()));
        }
    }

    public void setLocked(String pin, long hostId, boolean locked) {
        LiveRoom room = requireRoom(pin);
        List<OutboundEvent> outbound;
        synchronized (room.lock) {
            room.requireHost(hostId);
            if (room.phase == RoomPhase.FINISHED) {
                throw new LiveException(Code.INVALID_STATE, "Phòng thi đã kết thúc");
            }
            room.locked = locked;
            Instant now = clock.instant();
            room.lastActivityAt = now;
            outbound = room.snapshotOutboundEvents("snapshot", now.toEpochMilli());
        }
        deliverEvents(room, outbound);
    }

    public void pauseRoom(String pin, long hostId) {
        LiveRoom room = requireRoom(pin);
        List<OutboundEvent> outbound;
        synchronized (room.lock) {
            room.requireHost(hostId);
            Instant now = clock.instant();
            room.pauseLocked(now);
            outbound = room.snapshotOutboundEvents("snapshot", now.toEpochMilli());
        }
        deliverEvents(room, outbound);
    }

    public void resumeRoom(String pin, long hostId) {
        LiveRoom room = requireRoom(pin);
        List<OutboundEvent> outbound;
        synchronized (room.lock) {
            room.requireHost(hostId);
            Instant now = clock.instant();
            long remainingMs = room.resumeLocked(now);
            if (room.phase == RoomPhase.QUESTION) {
                scheduleQuestionTimeoutLocked(room, room.phaseEpoch, remainingMs);
            } else {
                scheduleRevealTimeoutLocked(room, room.phaseEpoch, remainingMs);
            }
            outbound = room.snapshotOutboundEvents("snapshot", now.toEpochMilli());
        }
        deliverEvents(room, outbound);
    }

    public void kickPlayer(String pin, long hostId, String playerId) {
        LiveRoom room = requireRoom(pin);
        List<EventSink> kickedSinks = new ArrayList<>();
        List<OutboundEvent> outbound;
        String eventName = "snapshot";

        synchronized (room.lock) {
            room.requireHost(hostId);
            RoomPlayer player = room.playersById.get(playerId);
            if (player == null || player.kicked) {
                return;
            }
            player.kicked = true;
            room.currentSubmissions.remove(playerId);
            room.lastRevealedSelectionByPlayerId.remove(playerId);
            room.completedAnswers.removeIf(a -> a.playerNickname().equals(player.nickname));
            CopyOnWriteArrayList<EventSink> removed = room.playerSinksById.remove(playerId);
            if (removed != null) {
                kickedSinks.addAll(removed);
            }

            Instant now = clock.instant();
            room.lastActivityAt = now;
            if (room.phase == RoomPhase.QUESTION && allActivePlayersSubmittedLocked(room)) {
                room.revealCurrentQuestionLocked(now);
                scheduleRevealTimeoutLocked(room, room.phaseEpoch, room.phaseDurationMs);
                eventName = "phase";
            }
            outbound = room.snapshotOutboundEvents(eventName, now.toEpochMilli());
        }

        for (EventSink sink : kickedSinks) {
            try {
                sink.send("kicked", "{\"message\":\"Bạn đã bị Host mời khỏi phòng\"}");
                sink.close();
            } catch (RuntimeException ignored) {
            }
        }
        deliverEvents(room, outbound);
    }

    public void startGame(String pin, long hostId) {
        LiveRoom room = requireRoom(pin);
        List<OutboundEvent> outbound;

        synchronized (room.lock) {
            room.requireHost(hostId);
            if (room.phase != RoomPhase.LOBBY) {
                throw new LiveException(Code.INVALID_STATE, "Phòng thi đã được bắt đầu");
            }
            if (room.activePlayerCount() < 1) {
                throw new LiveException(Code.INVALID_STATE, "Cần ít nhất 1 người chơi để bắt đầu");
            }
            Instant now = clock.instant();
            room.startedAt = now;
            room.openQuestionLocked(0, now);
            scheduleQuestionTimeoutLocked(room, room.phaseEpoch, room.phaseDurationMs);
            outbound = room.snapshotOutboundEvents("phase", now.toEpochMilli());
        }
        deliverEvents(room, outbound);
    }

    public SubmitResult submitAnswer(String pin, String playerToken, int questionIndex, List<Integer> selectedOptionIndices) {
        LiveRoom room = requireRoom(pin);
        List<OutboundEvent> outbound;
        SubmitResult result;

        synchronized (room.lock) {
            RoomPlayer player = room.playersByToken.get(playerToken);
            if (player == null) {
                throw new LiveException(Code.UNAUTHORIZED, "Phiên người chơi không hợp lệ");
            }
            if (player.kicked) {
                throw new LiveException(Code.PLAYER_KICKED, "Bạn đã bị mời khỏi phòng");
            }
            if (room.paused) {
                throw new LiveException(Code.INVALID_STATE, "Phòng thi đang tạm dừng");
            }
            if (room.phase != RoomPhase.QUESTION || questionIndex != room.currentQuestionIndex) {
                throw new LiveException(Code.QUESTION_CLOSED, "Câu hỏi đã đóng hoặc không khớp thứ tự");
            }
            if (player.submittedQuestionIndex == questionIndex) {
                throw new LiveException(Code.ALREADY_SUBMITTED, "Bạn đã nộp đáp án cho câu hỏi này");
            }
            Instant now = clock.instant();
            long nowMs = now.toEpochMilli();
            if (nowMs > room.phaseEndsAtMs) {
                throw new LiveException(Code.QUESTION_CLOSED, "Đã hết thời gian trả lời");
            }

            PreparedQuestion q = room.questions.get(questionIndex);
            List<Integer> normalized = LiveRoom.normalizeSelection(q.type, q.optionLabels.size(), selectedOptionIndices);
            long responseMs = Math.max(0L, Math.min(q.timeLimitMs, nowMs - room.questionStartedAtMs));

            room.currentSubmissions.put(player.id, new PendingSubmission(player.id, normalized, responseMs));
            player.submittedQuestionIndex = questionIndex;
            room.lastActivityAt = now;

            boolean revealed = false;
            String eventName = "snapshot";
            if (allActivePlayersSubmittedLocked(room)) {
                room.revealCurrentQuestionLocked(now);
                scheduleRevealTimeoutLocked(room, room.phaseEpoch, room.phaseDurationMs);
                revealed = true;
                eventName = "phase";
            }
            result = new SubmitResult(true, revealed, room.currentSubmissions.size(), room.activePlayerCount());
            outbound = room.snapshotOutboundEvents(eventName, nowMs);
        }

        deliverEvents(room, outbound);
        return result;
    }

    public void revealNow(String pin, long hostId) {
        LiveRoom room = requireRoom(pin);
        List<OutboundEvent> outbound;
        synchronized (room.lock) {
            room.requireHost(hostId);
            if (room.phase != RoomPhase.QUESTION) {
                throw new LiveException(Code.INVALID_STATE, "Chỉ có thể chốt câu khi đang ở pha câu hỏi");
            }
            Instant now = clock.instant();
            room.revealCurrentQuestionLocked(now);
            scheduleRevealTimeoutLocked(room, room.phaseEpoch, room.phaseDurationMs);
            outbound = room.snapshotOutboundEvents("phase", now.toEpochMilli());
        }
        deliverEvents(room, outbound);
    }

    public void nextStep(String pin, long hostId) {
        LiveRoom room = requireRoom(pin);
        List<OutboundEvent> outbound;
        CompletedRoomData completedData = null;

        synchronized (room.lock) {
            room.requireHost(hostId);
            if (room.phase != RoomPhase.REVEAL) {
                throw new LiveException(Code.INVALID_STATE, "Chỉ có thể chuyển câu khi đang ở pha xem đáp án");
            }
            Instant now = clock.instant();
            int nextIndex = room.currentQuestionIndex + 1;
            if (nextIndex < room.questions.size()) {
                room.openQuestionLocked(nextIndex, now);
                scheduleQuestionTimeoutLocked(room, room.phaseEpoch, room.phaseDurationMs);
            } else {
                completedData = room.finishRoomLocked(now);
            }
            outbound = room.snapshotOutboundEvents("phase", now.toEpochMilli());
        }

        if (completedData != null) {
            onCompleted.onRoomCompleted(completedData);
        }
        deliverEvents(room, outbound);
    }

    public void endRoomEarly(String pin, long hostId) {
        LiveRoom room = requireRoom(pin);
        List<OutboundEvent> outbound;
        CompletedRoomData completedData;

        synchronized (room.lock) {
            room.requireHost(hostId);
            if (room.phase == RoomPhase.FINISHED) {
                throw new LiveException(Code.INVALID_STATE, "Phòng thi đã kết thúc");
            }
            Instant now = clock.instant();
            completedData = room.finishRoomLocked(now);
            outbound = room.snapshotOutboundEvents("phase", now.toEpochMilli());
        }

        if (completedData != null) {
            onCompleted.onRoomCompleted(completedData);
        }
        deliverEvents(room, outbound);
    }

    public Subscription subscribeHost(String pin, long hostId, EventSink sink) {
        LiveRoom room = requireRoom(pin);
        String snapshotJson;
        long version;
        synchronized (room.lock) {
            room.requireHost(hostId);
            room.hostSinks.add(sink);
            version = room.stateVersion;
            snapshotJson = RoomJsonSerializer.serializeHostState(room.toHostState(clock.instant().toEpochMilli()));
        }
        sendInitialSnapshot(room, sink, version, snapshotJson, null);
        return () -> {
            room.hostSinks.remove(sink);
            sink.close();
        };
    }

    public Subscription subscribePlayer(String pin, String playerToken, EventSink sink) {
        LiveRoom room = requireRoom(pin);
        String playerId;
        String snapshotJson;
        long version;
        synchronized (room.lock) {
            RoomPlayer player = room.playersByToken.get(playerToken);
            if (player == null) {
                throw new LiveException(Code.UNAUTHORIZED, "Phiên người chơi không hợp lệ");
            }
            if (player.kicked) {
                throw new LiveException(Code.PLAYER_KICKED, "Bạn đã bị mời khỏi phòng");
            }
            playerId = player.id;
            room.playerSinksById.computeIfAbsent(playerId, k -> new CopyOnWriteArrayList<>()).add(sink);
            version = room.stateVersion;
            snapshotJson = RoomJsonSerializer.serializePlayerState(room.toPlayerState(player, clock.instant().toEpochMilli()));
        }
        sendInitialSnapshot(room, sink, version, snapshotJson, playerId);
        return () -> {
            CopyOnWriteArrayList<EventSink> list = room.playerSinksById.get(playerId);
            if (list != null) {
                list.remove(sink);
            }
            sink.close();
        };
    }

    public Optional<Subscription> awaitHostUpdate(String pin, long hostId, long sinceVersion, EventSink sink) {
        LiveRoom room = requireRoom(pin);
        String immediateJson = null;
        long version = -1;
        synchronized (room.lock) {
            room.requireHost(hostId);
            if (sinceVersion < 0 || room.stateVersion != sinceVersion) {
                version = room.stateVersion;
                immediateJson = RoomJsonSerializer.serializeHostState(room.toHostState(clock.instant().toEpochMilli()));
            } else {
                room.hostSinks.add(sink);
            }
        }
        if (immediateJson != null) {
            try {
                sink.send("snapshot", version, immediateJson);
            } catch (RuntimeException e) {
                sink.close();
            }
            return Optional.empty();
        }
        return Optional.of(() -> {
            room.hostSinks.remove(sink);
            sink.close();
        });
    }

    public Optional<Subscription> awaitPlayerUpdate(String pin, String playerToken, long sinceVersion, EventSink sink) {
        LiveRoom room = requireRoom(pin);
        String playerId;
        String immediateJson = null;
        long version = -1;
        synchronized (room.lock) {
            RoomPlayer player = room.playersByToken.get(playerToken);
            if (player == null) {
                throw new LiveException(Code.UNAUTHORIZED, "Phiên người chơi không hợp lệ");
            }
            if (player.kicked) {
                throw new LiveException(Code.PLAYER_KICKED, "Bạn đã bị mời khỏi phòng");
            }
            playerId = player.id;
            if (sinceVersion < 0 || room.stateVersion != sinceVersion) {
                version = room.stateVersion;
                immediateJson = RoomJsonSerializer.serializePlayerState(room.toPlayerState(player, clock.instant().toEpochMilli()));
            } else {
                room.playerSinksById.computeIfAbsent(playerId, k -> new CopyOnWriteArrayList<>()).add(sink);
            }
        }
        if (immediateJson != null) {
            try {
                sink.send("snapshot", version, immediateJson);
            } catch (RuntimeException e) {
                sink.close();
            }
            return Optional.empty();
        }
        return Optional.of(() -> {
            CopyOnWriteArrayList<EventSink> list = room.playerSinksById.get(playerId);
            if (list != null) {
                list.remove(sink);
            }
            sink.close();
        });
    }

    public int cleanupIdleRooms() {
        Instant now = clock.instant();
        List<String> pins = new ArrayList<>(rooms.keySet());
        int removedCount = 0;

        for (String pin : pins) {
            LiveRoom room = rooms.get(pin);
            if (room == null) {
                continue;
            }
            CompletedRoomData archiveData = null;
            List<EventSink> sinksToClose = new ArrayList<>();
            boolean remove = false;

            synchronized (room.lock) {
                if (room.phase == RoomPhase.FINISHED) {
                    if (room.finishedAt != null && Duration.between(room.finishedAt, now).toMinutes() >= FINISHED_IDLE_MINUTES) {
                        remove = true;
                    }
                } else if (Duration.between(room.lastActivityAt, now).toMinutes() >= ACTIVE_IDLE_MINUTES) {
                    archiveData = room.finishRoomLocked(now);
                    remove = true;
                }
                if (remove) {
                    sinksToClose.addAll(room.hostSinks);
                    room.hostSinks.clear();
                    for (CopyOnWriteArrayList<EventSink> list : room.playerSinksById.values()) {
                        sinksToClose.addAll(list);
                        list.clear();
                    }
                }
            }

            if (archiveData != null) {
                onCompleted.onRoomCompleted(archiveData);
            }
            if (remove && rooms.remove(pin, room)) {
                removedCount++;
                for (EventSink sink : sinksToClose) {
                    try {
                        sink.close();
                    } catch (RuntimeException ignored) {
                    }
                }
            }
        }
        return removedCount;
    }

    @Override
    public void close() {
        scheduler.shutdownNow();
        for (LiveRoom room : rooms.values()) {
            synchronized (room.lock) {
                room.cancelTimerLocked();
                for (EventSink sink : room.hostSinks) {
                    sink.close();
                }
                room.hostSinks.clear();
                for (CopyOnWriteArrayList<EventSink> list : room.playerSinksById.values()) {
                    for (EventSink sink : list) {
                        sink.close();
                    }
                    list.clear();
                }
            }
        }
        rooms.clear();
    }

    private void scheduleQuestionTimeoutLocked(LiveRoom room, long expectedEpoch, long delayMs) {
        room.phaseTimer = scheduler.schedule(
            () -> handleQuestionTimeout(room, expectedEpoch),
            delayMs,
            TimeUnit.MILLISECONDS
        );
    }

    private void scheduleRevealTimeoutLocked(LiveRoom room, long expectedEpoch, long delayMs) {
        room.phaseTimer = scheduler.schedule(
            () -> handleRevealTimeout(room, expectedEpoch),
            delayMs,
            TimeUnit.MILLISECONDS
        );
    }

    private void handleQuestionTimeout(LiveRoom room, long expectedEpoch) {
        List<OutboundEvent> outbound;
        synchronized (room.lock) {
            if (room.phase != RoomPhase.QUESTION || room.paused || room.phaseEpoch != expectedEpoch) {
                return;
            }
            Instant now = clock.instant();
            room.revealCurrentQuestionLocked(now);
            scheduleRevealTimeoutLocked(room, room.phaseEpoch, room.phaseDurationMs);
            outbound = room.snapshotOutboundEvents("phase", now.toEpochMilli());
        }
        deliverEvents(room, outbound);
    }

    private void handleRevealTimeout(LiveRoom room, long expectedEpoch) {
        List<OutboundEvent> outbound;
        CompletedRoomData completedData = null;
        synchronized (room.lock) {
            if (room.phase != RoomPhase.REVEAL || room.paused || room.phaseEpoch != expectedEpoch) {
                return;
            }
            Instant now = clock.instant();
            int nextIndex = room.currentQuestionIndex + 1;
            if (nextIndex < room.questions.size()) {
                room.openQuestionLocked(nextIndex, now);
                scheduleQuestionTimeoutLocked(room, room.phaseEpoch, room.phaseDurationMs);
            } else {
                completedData = room.finishRoomLocked(now);
            }
            outbound = room.snapshotOutboundEvents("phase", now.toEpochMilli());
        }
        if (completedData != null) {
            onCompleted.onRoomCompleted(completedData);
        }
        deliverEvents(room, outbound);
    }

    private void sendInitialSnapshot(LiveRoom room, EventSink sink, long version, String json, String playerId) {
        OutboundEvent event = new OutboundEvent(sink, "snapshot", version, json, playerId);
        try {
            if (!sink.isOpen()) {
                room.removeDeadSink(event);
                return;
            }
            sink.send("snapshot", version, json);
        } catch (RuntimeException e) {
            room.removeDeadSink(event);
        }
    }

    private void deliverEvents(LiveRoom room, List<OutboundEvent> outbound) {
        // Deliver network I/O outside room.lock so slow clients never block room state.
        if (outbound == null || outbound.isEmpty()) {
            return;
        }
        for (OutboundEvent event : outbound) {
            try {
                if (!event.sink().isOpen()) {
                    room.removeDeadSink(event);
                    continue;
                }
                event.sink().send(event.eventName(), event.version(), event.json());
            } catch (RuntimeException e) {
                room.removeDeadSink(event);
            }
        }
    }

    private void cleanupSafely() {
        try {
            cleanupIdleRooms();
        } catch (RuntimeException ignored) {
        }
    }

    private LiveRoom requireRoom(String pin) {
        String cleanPin = pin == null ? "" : pin.trim();
        LiveRoom room = rooms.get(cleanPin);
        if (room == null) {
            throw new LiveException(Code.ROOM_NOT_FOUND, "Không tìm thấy phòng với mã PIN này");
        }
        return room;
    }

    private static boolean allActivePlayersSubmittedLocked(LiveRoom room) {
        int active = room.activePlayerCount();
        return active > 0 && room.currentSubmissions.size() >= active;
    }

    private static String normalizeNickname(String nickname) {
        if (nickname == null) {
            throw new LiveException(Code.INVALID_NICKNAME, "Biệt danh không được để trống");
        }
        String trimmed = nickname.trim();
        if (trimmed.isEmpty() || trimmed.length() > 24) {
            throw new LiveException(Code.INVALID_NICKNAME, "Biệt danh phải dài từ 1 đến 24 ký tự");
        }
        return trimmed;
    }
}
