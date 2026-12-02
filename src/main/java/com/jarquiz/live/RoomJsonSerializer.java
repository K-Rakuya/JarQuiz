package com.jarquiz.live;

import java.util.List;

final class RoomJsonSerializer {
    private RoomJsonSerializer() {
    }

    static String serializeHostState(HostRoomState s) {
        StringBuilder sb = new StringBuilder();
        sb.append('{');
        field(sb, "pin", s.pin()).append(',');
        field(sb, "quizTitle", s.quizTitle()).append(',');
        field(sb, "phase", s.phase().name()).append(',');
        sb.append("\"locked\":").append(s.locked()).append(',');
        sb.append("\"paused\":").append(s.paused()).append(',');
        sb.append("\"settings\":{")
          .append("\"shuffleQuestions\":").append(s.settings().shuffleQuestions()).append(',')
          .append("\"shuffleOptions\":").append(s.settings().shuffleOptions()).append(',')
          .append("\"maxPlayers\":").append(s.settings().maxPlayers()).append(',')
          .append("\"allowLateJoin\":").append(s.settings().allowLateJoin()).append(',')
          .append("\"revealDurationSec\":").append(s.settings().revealDurationSec()).append("},");
        sb.append("\"currentQuestionIndex\":").append(s.currentQuestionIndex()).append(',');
        sb.append("\"totalQuestions\":").append(s.totalQuestions()).append(',');
        sb.append("\"serverNowMs\":").append(s.serverNowMs()).append(',');
        sb.append("\"phaseEndsAtMs\":").append(s.phaseEndsAtMs()).append(',');
        sb.append("\"phaseDurationMs\":").append(s.phaseDurationMs()).append(',');
        sb.append("\"pausedRemainingMs\":").append(s.pausedRemainingMs()).append(',');
        sb.append("\"answeredCount\":").append(s.answeredCount()).append(',');
        sb.append("\"activePlayerCount\":").append(s.activePlayerCount()).append(',');
        sb.append("\"currentQuestion\":");
        appendHostQuestion(sb, s.currentQuestion());
        sb.append(",\"players\":");
        appendLeaderboard(sb, s.players());
        sb.append('}');
        return sb.toString();
    }

    static String serializePlayerState(PlayerRoomState s) {
        StringBuilder sb = new StringBuilder();
        sb.append('{');
        field(sb, "pin", s.pin()).append(',');
        field(sb, "quizTitle", s.quizTitle()).append(',');
        field(sb, "phase", s.phase().name()).append(',');
        sb.append("\"paused\":").append(s.paused()).append(',');
        field(sb, "playerId", s.playerId()).append(',');
        field(sb, "nickname", s.nickname()).append(',');
        sb.append("\"score\":").append(s.score()).append(',');
        sb.append("\"streak\":").append(s.streak()).append(',');
        sb.append("\"rank\":").append(s.rank()).append(',');
        sb.append("\"totalPlayers\":").append(s.totalPlayers()).append(',');
        sb.append("\"currentQuestionIndex\":").append(s.currentQuestionIndex()).append(',');
        sb.append("\"totalQuestions\":").append(s.totalQuestions()).append(',');
        sb.append("\"serverNowMs\":").append(s.serverNowMs()).append(',');
        sb.append("\"phaseEndsAtMs\":").append(s.phaseEndsAtMs()).append(',');
        sb.append("\"phaseDurationMs\":").append(s.phaseDurationMs()).append(',');
        sb.append("\"pausedRemainingMs\":").append(s.pausedRemainingMs()).append(',');
        sb.append("\"alreadySubmitted\":").append(s.alreadySubmitted()).append(',');
        sb.append("\"lastCorrect\":").append(s.lastCorrect()).append(',');
        sb.append("\"lastPointsAwarded\":").append(s.lastPointsAwarded()).append(',');
        sb.append("\"currentQuestion\":");
        appendPlayerQuestion(sb, s.phase(), s.currentQuestion());
        sb.append(",\"topLeaderboard\":");
        appendLeaderboard(sb, s.topLeaderboard());
        sb.append('}');
        return sb.toString();
    }

    private static void appendHostQuestion(StringBuilder sb, HostRoomState.HostQuestionView q) {
        if (q == null) {
            sb.append("null");
            return;
        }
        sb.append('{');
        sb.append("\"index\":").append(q.index()).append(',');
        field(sb, "type", q.type().name()).append(',');
        field(sb, "prompt", q.prompt()).append(',');
        sb.append("\"timeLimitSec\":").append(q.timeLimitSec()).append(',');
        sb.append("\"basePoints\":").append(q.basePoints()).append(',');
        sb.append("\"optionLabels\":");
        appendStringArray(sb, q.optionLabels());
        sb.append(",\"correctOptionIndices\":");
        appendIntArray(sb, q.correctOptionIndices());
        sb.append(",\"optionCounts\":");
        appendIntArray(sb, q.optionCounts());
        sb.append('}');
    }

    private static void appendPlayerQuestion(StringBuilder sb, RoomPhase phase, PlayerRoomState.PlayerQuestionView q) {
        if (q == null) {
            sb.append("null");
            return;
        }
        sb.append('{');
        sb.append("\"index\":").append(q.index()).append(',');
        field(sb, "type", q.type().name()).append(',');
        field(sb, "prompt", q.prompt()).append(',');
        sb.append("\"timeLimitSec\":").append(q.timeLimitSec()).append(',');
        sb.append("\"basePoints\":").append(q.basePoints()).append(',');
        sb.append("\"optionLabels\":");
        appendStringArray(sb, q.optionLabels());
        // Never emit answer key fields while QUESTION is live.
        if (phase != RoomPhase.QUESTION) {
            sb.append(",\"correctOptionIndices\":");
            appendIntArray(sb, q.correctOptionIndices());
            sb.append(",\"selectedIndices\":");
            appendIntArray(sb, q.selectedIndices());
        }
        sb.append('}');
    }

    private static void appendLeaderboard(StringBuilder sb, List<LeaderboardEntry> entries) {
        sb.append('[');
        for (int i = 0; i < entries.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            LeaderboardEntry e = entries.get(i);
            sb.append('{')
              .append("\"rank\":").append(e.rank()).append(',')
              .append("\"playerId\":").append(quote(e.playerId())).append(',')
              .append("\"nickname\":").append(quote(e.nickname())).append(',')
              .append("\"score\":").append(e.score()).append(',')
              .append("\"streak\":").append(e.streak()).append(',')
              .append("\"correctCount\":").append(e.correctCount()).append(',')
              .append("\"correctResponseMs\":").append(e.correctResponseMs())
              .append('}');
        }
        sb.append(']');
    }

    private static void appendStringArray(StringBuilder sb, List<String> items) {
        sb.append('[');
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(quote(items.get(i)));
        }
        sb.append(']');
    }

    private static void appendIntArray(StringBuilder sb, List<Integer> items) {
        sb.append('[');
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(items.get(i));
        }
        sb.append(']');
    }

    private static StringBuilder field(StringBuilder sb, String key, String value) {
        return sb.append(quote(key)).append(':').append(quote(value));
    }

    private static String quote(String raw) {
        if (raw == null) {
            return "null";
        }
        StringBuilder sb = new StringBuilder(raw.length() + 2);
        sb.append('"');
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        sb.append('"');
        return sb.toString();
    }
}
