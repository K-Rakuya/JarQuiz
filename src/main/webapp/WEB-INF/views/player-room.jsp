<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ page import="com.jarquiz.live.PlayerRoomState" %>
<%
    String pin = (String) request.getAttribute("pin");
    PlayerRoomState state = (PlayerRoomState) request.getAttribute("playerState");
%>
<!DOCTYPE html>
<html lang="vi">
<head>
    <title>Phòng <%= Html.esc(pin) %> — JarQuiz</title>
    <%@ include file="/WEB-INF/views/fragments/head.jspf" %>
    <script defer src="<%= request.getContextPath() %>/assets/js/player-room.js"></script>
</head>
<body>
<header class="topbar">
    <div class="topbar-inner">
        <div>
            <strong class="mono">PIN <%= Html.esc(pin) %></strong>
            <span class="muted"> · <%= Html.esc(state.nickname()) %></span>
        </div>
        <div class="topbar-actions">
            <span id="playerScoreBadge" class="badge badge-accent"><%= state.score() %> đ</span>
            <span id="playerStreakBadge" class="badge">Chuỗi: <%= state.streak() %></span>
            <button type="button" id="themeToggle" class="theme-toggle" title="Đổi giao diện Sáng / Tối" aria-label="Đổi giao diện Sáng / Tối">
                <svg class="icon-sun" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
                    <circle cx="12" cy="12" r="4"></circle>
                    <path d="M12 2v2m0 16v2M4.93 4.93l1.41 1.41m11.32 11.32l1.41 1.41M2 12h2m16 0h2M4.93 19.07l1.41-1.41m11.32-11.32l1.41-1.41"></path>
                </svg>
                <svg class="icon-moon" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
                    <path d="M21 12.79A9 9 0 1 1 11.21 3 7 7 0 0 0 21 12.79z"></path>
                </svg>
            </button>
        </div>
    </div>
</header>

<main id="playerRoomApp" class="container container-narrow"
      data-pin="<%= Html.attr(pin) %>"
      data-context="<%= Html.attr(request.getContextPath()) %>">

    <div id="playerStatusAlert" class="alert alert-error" style="display:none;"></div>

    <section id="pLobby" class="card" style="text-align:center;">
        <h1 style="font-size:1.35rem;"><%= Html.esc(state.quizTitle()) %></h1>
        <p class="muted" style="margin-bottom:0;">Đã vào phòng thành công! Đang chờ Host bắt đầu...</p>
    </section>

    <section id="pQuestion" class="card" style="display:none;">
        <div class="row-between">
            <span id="pQuestionNum" class="badge badge-accent"></span>
            <strong id="pTimerSec" class="mono">--s</strong>
        </div>
        <div class="timer-track">
            <div id="pTimerBar" class="timer-fill"></div>
        </div>
        <h2 id="pPrompt" style="font-size:1.2rem;"></h2>
        <p id="pTypeHint" class="muted" style="font-size:0.86rem;margin-top:0;"></p>
        <div id="pOptions" class="options-grid"></div>
        <button type="button" id="pSubmitMultiBtn" class="btn btn-primary btn-block" style="display:none;margin-top:1rem;">Gửi câu trả lời</button>
        <div id="pSubmittedMsg" class="alert alert-info" style="display:none;margin-top:1rem;margin-bottom:0;">
            Đã ghi nhận câu trả lời. Đang chờ các người chơi khác...
        </div>
    </section>

    <section id="pReveal" class="card" style="display:none;text-align:center;">
        <h2 id="pRevealTitle"></h2>
        <p id="pRevealPoints" style="font-size:1.15rem;font-weight:700;"></p>
        <div id="pRevealOptions" class="options-grid" style="text-align:left;"></div>
    </section>

    <section id="pLeaderboard" class="card" style="display:none;">
        <h2 id="pBoardTitle" style="text-align:center;"></h2>
        <p id="pMyRank" style="text-align:center;font-weight:600;"></p>
        <div class="table-wrap">
            <table>
                <thead>
                <tr>
                    <th>#</th>
                    <th>Người chơi</th>
                    <th>Điểm</th>
                </tr>
                </thead>
                <tbody id="pBoardBody"></tbody>
            </table>
        </div>
        <div id="pFinishedHome" style="display:none;margin-top:1rem;text-align:center;">
            <a class="btn btn-primary" href="<%= request.getContextPath() %>/">Về trang chủ</a>
        </div>
    </section>
</main>
</body>
</html>
