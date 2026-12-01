<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ page import="com.jarquiz.report.*" %>
<%
    SessionReportDetail detail = (SessionReportDetail) request.getAttribute("detail");
    SessionReportSummary summary = detail.summary();
    QuestionStatRow hardest = detail.hardestQuestion();
%>
<!DOCTYPE html>
<html lang="vi">
<head>
    <title>Báo cáo: <%= Html.esc(summary.quizTitle()) %> — JarQuiz</title>
    <%@ include file="/WEB-INF/views/fragments/head.jspf" %>
</head>
<body>
<%@ include file="/WEB-INF/views/fragments/navbar.jspf" %>
<main class="container">
    <div class="row-between" style="margin-bottom:1.25rem;">
        <div>
            <h1><%= Html.esc(summary.quizTitle()) %></h1>
            <p class="muted" style="margin:0;">Mã PIN: <span class="mono"><%= Html.esc(summary.pinCode()) %></span> · <%= summary.totalQuestions() %> câu hỏi · <%= summary.playerCount() %> người chơi</p>
        </div>
        <div class="row-actions">
            <a class="btn btn-primary" href="<%= request.getContextPath() %>/host/reports/<%= summary.sessionId() %>/export.csv">Tải báo cáo CSV</a>
            <a class="btn" href="<%= request.getContextPath() %>/host/reports">Danh sách báo cáo</a>
        </div>
    </div>

    <% if (hardest != null) { %>
        <div class="card" style="margin-bottom:1.25rem;">
            <span class="badge">Câu hỏi khó nhất</span>
            <p style="margin:0.5rem 0 0.25rem;font-weight:600;">Câu <%= hardest.questionIndex() + 1 %>: <%= Html.esc(hardest.prompt()) %></p>
            <p class="muted" style="margin:0;font-size:0.9rem;">Tỉ lệ đúng: <strong><%= hardest.accuracyPercent() %>%</strong> (<%= hardest.correctAnswers() %>/<%= hardest.totalAnswers() %> lượt) · Thời gian TB: <%= hardest.averageResponseMs() %> ms</p>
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
                        <td>#<%= q.questionIndex() + 1 %></td>
                        <td><%= Html.esc(q.prompt()) %></td>
                        <td><%= q.correctAnswers() %> / <%= q.totalAnswers() %></td>
                        <td style="min-width:160px;">
                            <div style="display:flex;align-items:center;gap:0.5rem;">
                                <div class="bar-track" style="flex:1;height:12px;">
                                    <div class="bar-fill correct" style="width:<%= Math.min(100, Math.max(0, q.accuracyPercent())) %>%;"></div>
                                </div>
                                <span><%= q.accuracyPercent() %>%</span>
                            </div>
                        </td>
                        <td><%= q.averageResponseMs() %> ms</td>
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
                    <th>TG đúng (ms)</th>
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
                        <td><%= p.correctResponseMs() %></td>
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
