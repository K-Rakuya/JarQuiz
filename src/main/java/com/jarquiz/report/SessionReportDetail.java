package com.jarquiz.report;

import java.util.List;

public record SessionReportDetail(
    SessionReportSummary summary,
    List<PlayerResultRow> players,
    List<QuestionStatRow> questionStats,
    QuestionStatRow hardestQuestion
) {
    public SessionReportDetail {
        players = List.copyOf(players);
        questionStats = List.copyOf(questionStats);
    }
}
