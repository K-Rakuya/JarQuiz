<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ page import="com.jarquiz.report.*" %>
<%
    SessionReportDetail detail = (SessionReportDetail) request.getAttribute("detail");
    SessionReportSummary summary = detail.summary();
    QuestionStatRow hardest = detail.hardestQuestion();
    double sumAcc = 0;
    for (QuestionStatRow q : detail.questionStats()) {
        sumAcc += q.accuracyPercent();
    }
    double avgAccuracy = detail.questionStats().isEmpty()
        ? 0.0
        : Math.round((sumAcc / detail.questionStats().size()) * 10.0) / 10.0;
%>
<!DOCTYPE html>
<html lang="vi">
<head>
    <title>Báo cáo: <%= Html.esc(summary.quizTitle()) %> — JarQuiz</title>
    <%@ include file="/WEB-INF/views/fragments/head.jspf" %>
</head>
<body>
<%@ include file="/WEB-INF/views/fragments/navbar.jspf" %>
<main class="container page-stage">
    <div class="row-between" style="margin-bottom:1.25rem;">
        <div>
            <h1><%= Html.esc(summary.quizTitle()) %></h1>
            <p class="muted" style="margin:0;">Mã PIN: <span class="mono"><%= Html.esc(summary.pinCode()) %></span></p>
        </div>
        <div class="row-actions">
            <a class="btn btn-primary" href="<%= request.getContextPath() %>/host/reports/<%= summary.sessionId() %>/export.csv">
                <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" aria-hidden="true">
                    <path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"></path>
                    <polyline points="7 10 12 15 17 10"></polyline>
                    <line x1="12" y1="15" x2="12" y2="3"></line>
                </svg>
                Tải báo cáo CSV
            </a>
            <a class="btn" href="<%= request.getContextPath() %>/host/reports">Danh sách báo cáo</a>
        </div>
    </div>

    <div class="kpi-grid">
        <div class="kpi-card">
            <div class="kpi-label">Người chơi</div>
            <div class="kpi-value"><%= summary.playerCount() %></div>
        </div>
        <div class="kpi-card">
            <div class="kpi-label">Số câu hỏi</div>
            <div class="kpi-value"><%= summary.totalQuestions() %></div>
        </div>
        <div class="kpi-card">
            <div class="kpi-label">Đúng trung bình</div>
            <div class="kpi-value"><%= avgAccuracy %>%</div>
        </div>
        <div class="kpi-card">
            <div class="kpi-label">Câu khó nhất</div>
            <div class="kpi-value"><%= hardest != null ? ("Câu #" + (hardest.questionIndex() + 1)) : "—" %></div>
        </div>
    </div>

    <% if (hardest != null) { %>
        <div class="card" style="margin-bottom:1.25rem;border-left:4px solid var(--warning);">
            <span class="badge badge-warning">Câu hỏi có tỉ lệ đúng thấp nhất</span>
            <p style="margin:0.5rem 0 0.25rem;font-weight:700;">Câu <%= hardest.questionIndex() + 1 %>: <%= Html.esc(hardest.prompt()) %></p>
            <p class="muted" style="margin:0;font-size:0.9rem;">
                Tỉ lệ đúng: <strong><%= hardest.accuracyPercent() %>%</strong> (<%= hardest.correctAnswers() %>/<%= hardest.totalAnswers() %> lượt) · Thời gian TB: <%= String.format(java.util.Locale.US, "%.1fs", hardest.averageResponseMs() / 1000.0) %>
            </p>
        </div>
    <% } %>

    <section class="card">
        <h2>Thống kê theo từng câu hỏi</h2>
        <div class="table-wrap">
            <table>
                <thead>
                <tr>
                    <th>Câu</th>
                    <th>Nội dung</th>
                    <th>Đúng / Tổng</th>
                    <th>Tỉ lệ đúng</th>
                    <th>TG trung bình</th>
                </tr>
                </thead>
                <tbody>
                <% for (QuestionStatRow q : detail.questionStats()) { %>
                    <tr>
                        <td><strong>#<%= q.questionIndex() + 1 %></strong></td>
                        <td><%= Html.esc(q.prompt()) %></td>
                        <td><%= q.correctAnswers() %> / <%= q.totalAnswers() %></td>
                        <td style="min-width:170px;">
                            <div style="display:flex;align-items:center;gap:0.55rem;">
                                <div class="bar-track" style="flex:1;height:12px;">
                                    <div class="bar-fill correct" style="width:<%= Math.min(100, Math.max(0, q.accuracyPercent())) %>%;"></div>
                                </div>
                                <span style="min-width:48px;"><%= q.accuracyPercent() %>%</span>
                            </div>
                        </td>
                        <td><%= String.format(java.util.Locale.US, "%.1fs", q.averageResponseMs() / 1000.0) %></td>
                    </tr>
                <% } %>
                </tbody>
            </table>
        </div>
    </section>

    <section class="card">
        <h2>Bảng xếp hạng toàn phiên</h2>
        <div class="table-wrap">
            <table>
                <thead>
                <tr>
                    <th>Hạng</th>
                    <th>Biệt danh</th>
                    <th>Tổng điểm</th>
                    <th>Số câu đúng</th>
                    <th>TG trả lời đúng</th>
                    <th>Chuỗi tối đa</th>
                </tr>
                </thead>
                <tbody>
                <% for (PlayerResultRow p : detail.players()) { %>
                    <tr>
                        <td><strong>#<%= p.finalRank() %></strong></td>
                        <td><%= Html.esc(p.nickname()) %></td>
                        <td><strong><%= p.totalScore() %></strong></td>
                        <td><%= p.correctCount() %></td>
                        <td><%= String.format(java.util.Locale.US, "%.1fs", p.correctResponseMs() / 1000.0) %></td>
                        <td><%= p.maxStreak() %></td>
                    </tr>
                <% } %>
                </tbody>
            </table>
        </div>
    </section>
</main>
</body>
</html>
