<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ page import="java.util.List, java.time.ZoneId, java.time.format.DateTimeFormatter, com.jarquiz.report.SessionReportSummary" %>
<%
    @SuppressWarnings("unchecked")
    List<SessionReportSummary> reports = (List<SessionReportSummary>) request.getAttribute("reports");
    DateTimeFormatter fmt = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(ZoneId.systemDefault());
%>
<!DOCTYPE html>
<html lang="vi">
<head>
    <title>Lịch sử báo cáo — JarQuiz</title>
    <%@ include file="/WEB-INF/views/fragments/head.jspf" %>
</head>
<body>
<%@ include file="/WEB-INF/views/fragments/navbar.jspf" %>
<main class="container page-stage">
    <div class="row-between" style="margin-bottom:1.25rem;">
        <div>
            <h1>Lịch sử các phiên thi</h1>
            <p class="muted" style="margin:0;">Thống kê chi tiết điểm số, tỉ lệ đúng và xuất tệp CSV</p>
        </div>
        <a class="btn" href="<%= request.getContextPath() %>/host/dashboard">Quay lại bộ câu hỏi</a>
    </div>

    <div class="card table-wrap">
        <% if (reports == null || reports.isEmpty()) { %>
            <p class="muted" style="margin:0;">Chưa có phiên thi nào hoàn tất.</p>
        <% } else { %>
            <table>
                <thead>
                <tr>
                    <th>Bộ câu hỏi</th>
                    <th>Mã phòng</th>
                    <th>Số câu</th>
                    <th>Người chơi</th>
                    <th>Hoàn tất lúc</th>
                    <th>Thao tác</th>
                </tr>
                </thead>
                <tbody>
                <% for (SessionReportSummary r : reports) { %>
                    <tr>
                        <td><strong><%= Html.esc(r.quizTitle()) %></strong></td>
                        <td class="mono"><%= Html.esc(r.pinCode()) %></td>
                        <td><%= r.totalQuestions() %></td>
                        <td><%= r.playerCount() %></td>
                        <td><%= fmt.format(r.finishedAt()) %></td>
                        <td>
                            <div class="row-actions">
                                <a class="btn btn-primary btn-sm" href="<%= request.getContextPath() %>/host/reports/<%= r.sessionId() %>">Chi tiết</a>
                                <a class="btn btn-sm" href="<%= request.getContextPath() %>/host/reports/<%= r.sessionId() %>/export.csv">CSV</a>
                            </div>
                        </td>
                    </tr>
                <% } %>
                </tbody>
            </table>
        <% } %>
    </div>
</main>
</body>
</html>
