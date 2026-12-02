package com.jarquiz.live;

public record RoomSettings(
    boolean shuffleQuestions,
    boolean shuffleOptions,
    int maxPlayers,
    boolean allowLateJoin,
    int revealDurationSec
) {
    public static final RoomSettings DEFAULT = new RoomSettings(false, false, 50, false, 4);

    public RoomSettings(boolean shuffleQuestions, boolean shuffleOptions, int maxPlayers, boolean allowLateJoin) {
        this(shuffleQuestions, shuffleOptions, maxPlayers, allowLateJoin, 4);
    }

    public RoomSettings {
        if (maxPlayers < 2 || maxPlayers > 200) {
            throw new LiveException(LiveException.Code.INVALID_STATE, "Sĩ số tối đa phải từ 2 đến 200 người");
        }
        if (revealDurationSec < 1 || revealDurationSec > 15) {
            throw new LiveException(LiveException.Code.INVALID_STATE, "Thời gian hiện đáp án phải từ 1 đến 15 giây");
        }
    }
}
