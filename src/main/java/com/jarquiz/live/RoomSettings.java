package com.jarquiz.live;

public record RoomSettings(
    boolean shuffleQuestions,
    boolean shuffleOptions,
    int maxPlayers,
    boolean allowLateJoin
) {
    public static final RoomSettings DEFAULT = new RoomSettings(false, false, 50, false);

    public RoomSettings {
        if (maxPlayers < 2 || maxPlayers > 200) {
            throw new LiveException(LiveException.Code.INVALID_STATE, "Sĩ số tối đa phải từ 2 đến 200 người");
        }
    }
}
