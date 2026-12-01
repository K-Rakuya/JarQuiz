<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ page import="com.jarquiz.live.HostRoomState" %>
<%
    String pin = (String) request.getAttribute("pin");
    HostRoomState state = (HostRoomState) request.getAttribute("roomState");
    String csrf = (String) request.getAttribute("csrfToken");
%>
<!DOCTYPE html>
<html lang="vi">
<head>
    <title>Điều khiển phòng <%= Html.esc(pin) %> — JarQuiz</title>
    <%@ include file="/WEB-INF/views/fragments/head.jspf" %>
    <script defer src="<%= request.getContextPath() %>/assets/js/host-room.js"></script>
</head>
<body>
<%@ include file="/WEB-INF/views/fragments/navbar.jspf" %>
<main id="hostRoomApp" class="container"
      data-pin="<%= Html.attr(pin) %>"
      data-csrf="<%= Html.attr(csrf) %>"
      data-context="<%= Html.attr(request.getContextPath()) %>">

    <div class="card" style="margin-bottom:1.25rem;">
        <div class="row-between">
            <div>
                <span id="phaseBadge" class="badge badge-accent"><%= state.phase().name() %></span>
                <h1 id="quizTitleHeading" style="margin-top:0.35rem;margin-bottom:0.15rem;"><%= Html.esc(state.quizTitle()) %></h1>
                <p id="progressMeta" class="muted" style="margin:0;">
                    PIN: <strong class="mono"><%= Html.esc(pin) %></strong> ·
                    <span id="questionCounter">0 / <%= state.totalQuestions() %></span> ·
                    <span id="answerCounter"><%= state.answeredCount() %> / <%= state.activePlayerCount() %> đã trả lời</span>
                </p>
            </div>
            <div class="row-actions">
                <button type="button" id="lockToggleBtn" class="btn btn-sm">Khóa phòng</button>
                <button type="button" id="endRoomBtn" class="btn btn-danger btn-sm">Kết thúc phòng</button>
            </div>
        </div>
    </div>

    <div id="hostError" class="alert alert-error" style="display:none;"></div>

    <section id="lobbyPanel" class="card" style="text-align:center;">
        <p class="muted" style="margin-bottom:0.4rem;">Người chơi nhập mã PIN tại trang chủ để tham gia</p>
        <div class="pin-banner mono"><%= Html.esc(pin) %></div>
        <div style="margin:1.5rem 0 0.75rem;text-align:left;">
            <div class="row-between">
                <h2 style="margin:0;font-size:1.05rem;">Người chơi trong phòng (<span id="lobbyCount"><%= state.activePlayerCount() %></span>)</h2>
                <button type="button" id="startGameBtn" class="btn btn-primary" <%= state.activePlayerCount() == 0 ? "disabled" : "" %>>Bắt đầu ngay</button>
            </div>
            <div id="lobbyPlayers" class="chip-list"></div>
        </div>
    </section>

    <section id="questionPanel" class="card" style="display:none;">
        <div class="row-between">
            <span id="questionTypeBadge" class="badge"></span>
            <strong id="timerSeconds" class="mono" style="font-size:1.25rem;">--s</strong>
        </div>
        <div class="timer-track">
            <div id="timerBar" class="timer-fill"></div>
        </div>
        <h2 id="questionPrompt" style="font-size:1.4rem;"></h2>
        <div id="hostOptionsGrid" class="options-grid"></div>
        <div class="row-between" style="margin-top:1.25rem;">
            <span id="questionAnswerMeta" class="muted"></span>
            <button type="button" id="revealNowBtn" class="btn btn-primary">Chốt câu ngay</button>
        </div>
    </section>

    <section id="revealPanel" class="card" style="display:none;">
        <span class="badge badge-success">Đáp án & Phân bố lựa chọn</span>
        <h2 id="revealPrompt" style="margin-top:0.5rem;"></h2>
        <div id="distributionBars" style="margin:1rem 0 1.25rem;"></div>
        <div class="row-actions" style="justify-content:flex-end;">
            <button type="button" id="revealNextBtn" class="btn btn-primary">Xem bảng xếp hạng</button>
        </div>
    </section>

    <section id="leaderboardPanel" class="card" style="display:none;">
        <div class="row-between" style="margin-bottom:1rem;">
            <h2 id="leaderboardHeading" style="margin:0;">Bảng xếp hạng</h2>
            <div class="row-actions">
                <button type="button" id="nextQuestionBtn" class="btn btn-primary">Câu tiếp theo</button>
                <a id="reportsLinkBtn" class="btn btn-primary" href="<%= request.getContextPath() %>/host/reports" style="display:none;">Xem báo cáo đã lưu</a>
            </div>
        </div>
        <div class="table-wrap">
            <table>
                <thead>
                <tr>
                    <th>Hạng</th>
                    <th>Biệt danh</th>
                    <th>Điểm</th>
                    <th>Số câu đúng</th>
                    <th>Chuỗi đúng</th>
                </tr>
                </thead>
                <tbody id="leaderboardBody"></tbody>
            </table>
        </div>
    </section>
</main>
</body>
</html>
