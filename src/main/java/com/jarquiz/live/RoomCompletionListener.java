package com.jarquiz.live;

import com.jarquiz.report.CompletedRoomData;

@FunctionalInterface
public interface RoomCompletionListener {
    void onRoomCompleted(CompletedRoomData data);
}
