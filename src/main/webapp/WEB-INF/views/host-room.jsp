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
<main id="hostRoomApp" class="container page-stage"
      data-pin="<%= Html.attr(pin) %>"
      data-csrf="<%= Html.attr(csrf) %>"
      data-context="<%= Html.attr(request.getContextPath()) %>">

    <div class="card" style="margin-bottom:1.25rem;">
        <div class="row-between">
            <div>
                <div class="row-actions" style="margin-bottom:0.4rem;">
                    <span id="phaseBadge" class="badge badge-accent"><%= state.phase().name() %></span>
                    <span id="questionCounter" class="badge">0 / <%= state.totalQuestions() %></span>
                    <span id="answerCounter" class="badge"><%= state.answeredCount() %> / <%= state.activePlayerCount() %> đã trả lời</span>
                </div>
                <h1 id="quizTitleHeading" style="margin:0 0 0.2rem;font-size:1.45rem;"><%= Html.esc(state.quizTitle()) %></h1>
                <p class="muted" style="margin:0;font-size:0.9rem;">
                    Mã phòng: <button type="button" id="copyPinInlineBtn" class="btn btn-sm mono" style="min-height:26px;padding:0.1rem 0.5rem;"><%= Html.esc(pin) %></button>
                    · Tự động hiện đáp án <%= state.settings().revealDurationSec() %> giây
                </p>
            </div>
            <div class="row-actions">
                <button type="button" id="pauseToggleBtn" class="btn btn-warning btn-sm" style="display:none;">Tạm dừng</button>
                <button type="button" id="lockToggleBtn" class="btn btn-sm">Khóa phòng</button>
                <button type="button" id="endRoomBtn" class="btn btn-danger btn-sm">Kết thúc</button>
            </div>
        </div>
    </div>

    <div id="hostPauseBanner" class="pause-banner">
        <span>Phiên thi đang tạm dừng — đồng hồ và lượt trả lời đã được đóng băng.</span>
        <button type="button" id="resumeBannerBtn" class="btn btn-primary btn-sm">Tiếp tục ngay</button>
    </div>

    <div id="hostError" class="alert alert-error" style="display:none;"></div>

    <section id="lobbyPanel" class="card stage-enter" style="text-align:center;">
        <p class="muted" style="margin-bottom:0.5rem;">Người chơi nhập mã PIN bên dưới tại trang chủ (nhấp vào mã để sao chép)</p>
        <button type="button" id="copyPinBannerBtn" class="pin-banner mono" title="Sao chép mã PIN">
            <span><%= Html.esc(pin) %></span>
            <svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" aria-hidden="true">
                <rect x="9" y="9" width="13" height="13" rx="2"></rect>
                <path d="M5 15H4a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h9a2 2 0 0 1 2 2v1"></path>
            </svg>
        </button>
        <div style="margin:1.75rem 0 0.5rem;text-align:left;">
            <div class="row-between">
                <h2 style="margin:0;font-size:1.08rem;">Người chơi đã tham gia (<span id="lobbyCount"><%= state.activePlayerCount() %></span>)</h2>
                <button type="button" id="startGameBtn" class="btn btn-primary" <%= state.activePlayerCount() == 0 ? "disabled" : "" %>>Bắt đầu phiên thi</button>
            </div>
            <div id="lobbyPlayers" class="chip-list"></div>
        </div>
    </section>

    <section id="questionPanel" class="card" style="display:none;">
        <div class="row-between">
            <span id="questionTypeBadge" class="badge badge-accent"></span>
            <strong id="timerSeconds" class="mono" style="font-size:1.35rem;">--s</strong>
        </div>
        <div class="timer-track">
            <div id="timerBar" class="timer-fill"></div>
        </div>
        <h2 id="questionPrompt" style="font-size:1.45rem;"></h2>
        <div id="hostOptionsGrid" class="options-grid"></div>
        <div class="row-between" style="margin-top:1.35rem;">
            <span id="questionAnswerMeta" class="muted"></span>
            <button type="button" id="revealNowBtn" class="btn btn-primary">Chốt câu ngay</button>
        </div>
    </section>

    <section id="revealPanel" class="card" style="display:none;">
        <div class="row-between">
            <span class="badge badge-success">Đáp án chính xác &amp; Thống kê</span>
            <span id="revealCountdownText" class="muted" style="font-size:0.9rem;font-weight:600;"></span>
        </div>
        <div class="timer-track" style="height:6px;margin:0.6rem 0 1rem;">
            <div id="revealTimerBar" class="timer-fill"></div>
        </div>
        <h2 id="revealPrompt" style="margin-top:0.25rem;"></h2>
        <div id="distributionBars" style="margin:1rem 0 1.25rem;"></div>
        <div class="row-actions" style="justify-content:flex-end;">
            <button type="button" id="revealPauseBtn" class="btn btn-warning">Tạm dừng</button>
            <button type="button" id="revealNextBtn" class="btn btn-primary">Sang câu tiếp ngay</button>
        </div>
    </section>

    <section id="finishedPanel" class="card" style="display:none;">
        <div class="row-between" style="margin-bottom:1rem;">
            <div>
                <span class="badge badge-success">Hoàn tất phiên thi</span>
                <h2 style="margin:0.35rem 0 0;">Bảng xếp hạng chung cuộc</h2>
            </div>
            <div class="row-actions">
                <a class="btn btn-primary" href="<%= request.getContextPath() %>/host/reports">Xem báo cáo &amp; tải CSV</a>
                <a class="btn" href="<%= request.getContextPath() %>/host/dashboard">Về danh sách đề</a>
            </div>
        </div>
        <div id="hostPodium" class="podium-grid"></div>
        <div class="table-wrap">
            <table>
                <thead>
                <tr>
                    <th>Hạng</th>
                    <th>Biệt danh</th>
                    <th>Tổng điểm</th>
                    <th>Số câu đúng</th>
                    <th>Chuỗi đúng</th>
                </tr>
                </thead>
                <tbody id="leaderboardBody"></tbody>
            </table>
        </div>
    </section>
</main>
<div id="copyToast" class="toast" role="status" aria-live="polite">Đã sao chép mã PIN</div>
</body>
</html>
