<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ page import="java.util.List, java.time.ZoneId, java.time.format.DateTimeFormatter, com.jarquiz.quiz.QuizSummary" %>
<%
    @SuppressWarnings("unchecked")
    List<QuizSummary> quizzes = (List<QuizSummary>) request.getAttribute("quizzes");
    String csrf = (String) request.getAttribute("csrfToken");
    String flashSuccess = (String) request.getAttribute("flashSuccess");
    String importError = (String) request.getAttribute("importError");
    DateTimeFormatter fmt = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(ZoneId.systemDefault());
    int totalQuizzes = quizzes == null ? 0 : quizzes.size();
    int totalQuestions = 0;
    if (quizzes != null) {
        for (QuizSummary q : quizzes) {
            totalQuestions += q.questionCount();
        }
    }
%>
<!DOCTYPE html>
<html lang="vi">
<head>
    <title>Quản lý bộ câu hỏi — JarQuiz</title>
    <%@ include file="/WEB-INF/views/fragments/head.jspf" %>
</head>
<body>
<%@ include file="/WEB-INF/views/fragments/navbar.jspf" %>
<main class="container page-stage">
    <div class="row-between" style="margin-bottom:1.25rem;">
        <div>
            <h1>Bộ câu hỏi của bạn</h1>
            <p class="muted" style="margin:0;">Soạn đề, nhập/xuất CSV hoặc JSON và mở phòng thi live</p>
        </div>
        <div class="row-actions">
            <a class="btn btn-primary" href="<%= request.getContextPath() %>/host/quizzes/new">+ Tạo bộ câu hỏi</a>
            <a class="btn" href="<%= request.getContextPath() %>/host/reports">Lịch sử báo cáo</a>
        </div>
    </div>

    <div class="kpi-grid" style="grid-template-columns:repeat(2, minmax(0, 260px));">
        <div class="kpi-card">
            <div class="kpi-label">Số bộ đề</div>
            <div class="kpi-value"><%= totalQuizzes %></div>
        </div>
        <div class="kpi-card">
            <div class="kpi-label">Tổng câu hỏi</div>
            <div class="kpi-value"><%= totalQuestions %></div>
        </div>
    </div>

    <% if ("saved".equals(flashSuccess)) { %>
        <div class="alert alert-success">Đã lưu bộ câu hỏi thành công.</div>
    <% } else if ("imported".equals(flashSuccess)) { %>
        <div class="alert alert-success">Đã nhập bộ câu hỏi thành công.</div>
    <% } else if ("deleted".equals(flashSuccess)) { %>
        <div class="alert alert-success">Đã xóa bộ câu hỏi.</div>
    <% } %>

    <% if (importError != null && !importError.isEmpty()) { %>
        <div class="alert alert-error"><%= Html.esc(importError) %></div>
    <% } %>

    <section class="grid-2" style="margin-bottom:1.5rem;">
        <% if (quizzes == null || quizzes.isEmpty()) { %>
            <div class="card">
                <p class="muted" style="margin:0;">Bạn chưa có bộ câu hỏi nào. Hãy bấm <strong>+ Tạo bộ câu hỏi</strong> để bắt đầu.</p>
            </div>
        <% } else { %>
            <% for (QuizSummary q : quizzes) { %>
                <article class="card quiz-card">
                    <div>
                        <div class="row-between" style="align-items:flex-start;">
                            <h2 style="font-size:1.15rem;margin-bottom:0.3rem;"><%= Html.esc(q.title()) %></h2>
                            <span class="badge badge-accent"><%= q.questionCount() %> câu</span>
                        </div>
                        <p class="muted quiz-desc" style="font-size:0.9rem;margin:0;"><%= Html.esc(q.description()) %></p>
                    </div>
                    <div>
                        <p class="muted" style="font-size:0.82rem;margin:0 0 0.8rem;">Cập nhật: <%= fmt.format(q.updatedAt()) %></p>
                        <div class="row-actions">
                            <button type="button" class="btn btn-primary btn-sm"
                                    data-launch-quiz="<%= q.id() %>"
                                    data-launch-title="<%= Html.attr(q.title()) %>">Mở phòng</button>
                            <a class="btn btn-sm" href="<%= request.getContextPath() %>/host/quizzes/<%= q.id() %>/edit">Sửa</a>
                            <a class="btn btn-sm" href="<%= request.getContextPath() %>/host/quizzes/<%= q.id() %>/export?format=json">JSON</a>
                            <a class="btn btn-sm" href="<%= request.getContextPath() %>/host/quizzes/<%= q.id() %>/export?format=csv">CSV</a>
                            <form method="post" action="<%= request.getContextPath() %>/host/quizzes/<%= q.id() %>/delete"
                                  onsubmit="return confirm('Xóa bộ câu hỏi này?');" style="display:inline;margin:0;">
                                <input type="hidden" name="_csrf" value="<%= Html.attr(csrf) %>">
                                <button type="submit" class="btn btn-danger btn-sm">Xóa</button>
                            </form>
                        </div>
                    </div>
                </article>
            <% } %>
        <% } %>
    </section>

    <details class="card import-panel" <%= (importError != null && !importError.isEmpty()) ? "open" : "" %>>
        <summary>
            <span>Nhập nhanh bộ câu hỏi từ JSON / CSV</span>
            <span class="badge">Mở rộng</span>
        </summary>
        <form method="post" action="<%= request.getContextPath() %>/host/quizzes/import" enctype="multipart/form-data" style="margin-top:1rem;">
            <input type="hidden" name="_csrf" value="<%= Html.attr(csrf) %>">
            <div class="grid-3">
                <div class="form-group">
                    <label for="format">Định dạng</label>
                    <select id="format" name="format" class="select">
                        <option value="json">JSON</option>
                        <option value="csv">CSV (RFC-4180)</option>
                    </select>
                </div>
                <div class="form-group">
                    <label for="importTitle">Tiêu đề (khi nhập CSV)</label>
                    <input id="importTitle" name="title" type="text" class="input" placeholder="Bộ đề nhập từ CSV">
                </div>
                <div class="form-group">
                    <label for="importFile">Chọn tệp (.json / .csv)</label>
                    <input id="importFile" name="file" type="file" class="input" accept=".json,.csv,.txt">
                </div>
            </div>
            <div class="form-group">
                <label for="importContent">Hoặc dán nội dung JSON / CSV trực tiếp</label>
                <textarea id="importContent" name="content" rows="4" class="textarea mono" placeholder='{"title":"...","questions":[...]}'></textarea>
            </div>
            <button type="submit" class="btn btn-primary">Nhập bộ câu hỏi</button>
        </form>
    </details>
</main>

<div id="launchModal" class="modal-backdrop" role="dialog" aria-modal="true" aria-labelledby="launchModalTitle">
    <div class="modal-panel">
        <h2 id="launchModalTitle" style="margin-bottom:0.25rem;">Cấu hình mở phòng thi</h2>
        <p id="launchQuizTitle" class="muted" style="margin-top:0;margin-bottom:1.1rem;"></p>
        <form method="post" action="<%= request.getContextPath() %>/host/rooms/create">
            <input type="hidden" name="_csrf" value="<%= Html.attr(csrf) %>">
            <input type="hidden" id="launchQuizId" name="quizId" value="">
            <div class="grid-2">
                <div class="form-group">
                    <label for="maxPlayers">Sĩ số tối đa (2-200)</label>
                    <input id="maxPlayers" name="maxPlayers" type="number" min="2" max="200" value="50" class="input">
                </div>
                <div class="form-group">
                    <label for="revealDurationSec">Hiện đáp án (1-15 giây)</label>
                    <input id="revealDurationSec" name="revealDurationSec" type="number" min="1" max="15" value="4" class="input">
                </div>
            </div>
            <label class="switch-row">
                <span>Trộn thứ tự câu hỏi</span>
                <input type="checkbox" class="switch-input" name="shuffleQuestions" value="true">
            </label>
            <label class="switch-row">
                <span>Trộn thứ tự đáp án theo phòng</span>
                <input type="checkbox" class="switch-input" name="shuffleOptions" value="true">
            </label>
            <label class="switch-row">
                <span>Cho phép người chơi vào giữa chừng</span>
                <input type="checkbox" class="switch-input" name="allowLateJoin" value="true">
            </label>
            <div class="row-actions" style="justify-content:flex-end;margin-top:1.25rem;">
                <button type="button" id="closeLaunchModal" class="btn">Hủy</button>
                <button type="submit" class="btn btn-primary">Tạo mã PIN ngay</button>
            </div>
        </form>
    </div>
</div>

<script>
    (function () {
        var modal = document.getElementById('launchModal');
        var idInput = document.getElementById('launchQuizId');
        var titleEl = document.getElementById('launchQuizTitle');
        document.querySelectorAll('[data-launch-quiz]').forEach(function (btn) {
            btn.addEventListener('click', function () {
                idInput.value = btn.getAttribute('data-launch-quiz');
                titleEl.textContent = btn.getAttribute('data-launch-title');
                modal.classList.add('open');
            });
        });
        document.getElementById('closeLaunchModal').addEventListener('click', function () {
            modal.classList.remove('open');
        });
        modal.addEventListener('click', function (e) {
            if (e.target === modal) modal.classList.remove('open');
        });
    })();
</script>
</body>
</html>
