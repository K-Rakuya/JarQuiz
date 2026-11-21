package com.jarquiz.report;

final class ReportCsvFormatter {
    private static final String UTF8_BOM = "\uFEFF";

    private ReportCsvFormatter() {
    }

    static String format(SessionReportDetail detail) {
        StringBuilder sb = new StringBuilder(UTF8_BOM);
        SessionReportSummary s = detail.summary();
        sb.append("Bo de,Ma PIN,So cau hoi,So nguoi choi\n");
        sb.append(csv(s.quizTitle())).append(',')
          .append(csv(s.pinCode())).append(',')
          .append(s.totalQuestions()).append(',')
          .append(s.playerCount()).append("\n\n");

        sb.append("Hang,Biet danh,Tong diem,So cau dung,Tong thoi gian dung (ms),Chuoi dung toi da\n");
        for (PlayerResultRow p : detail.players()) {
            sb.append(p.finalRank()).append(',')
              .append(csv(p.nickname())).append(',')
              .append(p.totalScore()).append(',')
              .append(p.correctCount()).append(',')
              .append(p.correctResponseMs()).append(',')
              .append(p.maxStreak()).append('\n');
        }

        sb.append("\nCau so,Noi dung cau hoi,Tong luot,Luot dung,Ti le dung (%),Thoi gian TB (ms)\n");
        for (QuestionStatRow q : detail.questionStats()) {
            sb.append(q.questionIndex() + 1).append(',')
              .append(csv(q.prompt())).append(',')
              .append(q.totalAnswers()).append(',')
              .append(q.correctAnswers()).append(',')
              .append(q.accuracyPercent()).append(',')
              .append(q.averageResponseMs()).append('\n');
        }
        return sb.toString();
    }

    private static String csv(String value) {
        if (value == null) {
            return "";
        }
        boolean needsQuotes = value.indexOf(',') >= 0 || value.indexOf('"') >= 0
            || value.indexOf('\n') >= 0 || value.indexOf('\r') >= 0;
        if (!needsQuotes) {
            return value;
        }
        return '"' + value.replace("\"", "\"\"") + '"';
    }
}
