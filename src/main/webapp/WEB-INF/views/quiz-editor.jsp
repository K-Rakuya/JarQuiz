<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ page import="java.util.List, com.jarquiz.quiz.*" %>
<%
    Quiz quiz = (Quiz) request.getAttribute("quiz");
    String csrf = (String) request.getAttribute("csrfToken");
    String error = (String) request.getAttribute("error");
    String titleVal = quiz != null ? quiz.title() : "";
    String descVal = quiz != null ? quiz.description() : "";
    List<Question> questions = quiz != null ? quiz.questions() : List.of();
%>
<!DOCTYPE html>
<html lang="vi">
<head>
    <title><%= quiz != null ? "Sửa bộ câu hỏi" : "Tạo bộ câu hỏi mới" %> — JarQuiz</title>
    <%@ include file="/WEB-INF/views/fragments/head.jspf" %>
    <script defer src="<%= request.getContextPath() %>/assets/js/quiz-editor.js"></script>
</head>
<body>
<%@ include file="/WEB-INF/views/fragments/navbar.jspf" %>
<main class="container container-medium page-stage">
    <div class="row-between" style="margin-bottom:1.25rem;">
        <h1><%= quiz != null ? "Chỉnh sửa bộ câu hỏi" : "Tạo bộ câu hỏi mới" %></h1>
        <a class="btn" href="<%= request.getContextPath() %>/host/dashboard">Quay lại</a>
    </div>

    <% if (error != null && !error.isEmpty()) { %>
        <div class="alert alert-error"><%= Html.esc(error) %></div>
    <% } %>

    <form id="quizForm" method="post" action="<%= request.getContextPath() %>/host/quizzes/save">
        <input type="hidden" name="_csrf" value="<%= Html.attr(csrf) %>">
        <input type="hidden" name="quizId" value="<%= quiz != null ? quiz.id() : "" %>">
        <input type="hidden" id="questionCount" name="questionCount" value="<%= questions.isEmpty() ? 1 : questions.size() %>">

        <div class="card">
            <div class="form-group">
                <label for="quizTitle">Tiêu đề bộ câu hỏi</label>
                <input id="quizTitle" name="title" type="text" required maxlength="120" class="input"
                       value="<%= Html.attr(titleVal) %>" placeholder="Ví dụ: Lập trình Java cơ bản">
            </div>
            <div class="form-group" style="margin-bottom:0;">
                <label for="quizDesc">Mô tả ngắn</label>
                <input id="quizDesc" name="description" type="text" maxlength="500" class="input"
                       value="<%= Html.attr(descVal) %>" placeholder="Mô tả nội dung hoặc lớp học">
            </div>
        </div>

        <div id="questionsContainer" style="margin-top:1.25rem;">
            <% if (questions.isEmpty()) { %>
                <div class="card question-card" data-q-index="0">
                    <div class="row-between" style="margin-bottom:0.85rem;">
                        <h3 class="q-heading" style="margin:0;">Câu hỏi #1</h3>
                        <div class="row-actions">
                            <button type="button" class="btn btn-sm move-up-btn" title="Chuyển lên">↑</button>
                            <button type="button" class="btn btn-sm move-down-btn" title="Chuyển xuống">↓</button>
                            <button type="button" class="btn btn-danger btn-sm remove-q-btn">Xóa câu</button>
                        </div>
                    </div>
                    <div class="grid-3">
                        <div class="form-group">
                            <label>Loại câu hỏi</label>
                            <select class="select q-type" name="q_0_type">
                                <option value="SINGLE_CHOICE" selected>Chọn 1 đáp án</option>
                                <option value="TRUE_FALSE">Đúng / Sai</option>
                                <option value="MULTI_SELECT">Chọn nhiều đáp án</option>
                            </select>
                        </div>
                        <div class="form-group">
                            <label>Thời gian (5-120 giây)</label>
                            <input type="number" class="input q-time" name="q_0_time" min="5" max="120" value="20" required>
                        </div>
                        <div class="form-group">
                            <label>Điểm gốc (100-5000)</label>
                            <input type="number" class="input q-points" name="q_0_points" min="100" max="5000" value="1000" required>
                        </div>
                    </div>
                    <div class="form-group">
                        <label>Nội dung câu hỏi</label>
                        <input type="text" class="input q-prompt" name="q_0_prompt" maxlength="500" required>
                    </div>
                    <div class="grid-2 option-list">
                        <% for (int o = 0; o < 4; o++) { %>
                            <div class="card-subtle opt-row <%= o == 0 ? "is-correct" : "" %>" data-opt-index="<%= o %>">
                                <div class="row-between" style="margin-bottom:0.4rem;">
                                    <span class="badge"><%= (char) ('A' + o) %></span>
                                    <label style="margin:0;font-weight:500;cursor:pointer;">
                                        <input type="radio" class="q-correct" name="q_0_correct" value="<%= o %>" <%= o == 0 ? "checked" : "" %>> Đáp án đúng
                                    </label>
                                </div>
                                <input type="text" class="input q-opt" name="q_0_opt_<%= o %>" maxlength="200" placeholder="Nhập đáp án <%= (char) ('A' + o) %>">
                            </div>
                        <% } %>
                    </div>
                </div>
            <% } else { %>
                <% for (int i = 0; i < questions.size(); i++) {
                    Question q = questions.get(i);
                    boolean isMulti = q.type() == QuestionType.MULTI_SELECT;
                    boolean isTf = q.type() == QuestionType.TRUE_FALSE;
                %>
                    <div class="card question-card" data-q-index="<%= i %>">
                        <div class="row-between" style="margin-bottom:0.85rem;">
                            <h3 class="q-heading" style="margin:0;">Câu hỏi #<%= i + 1 %></h3>
                            <div class="row-actions">
                                <button type="button" class="btn btn-sm move-up-btn" title="Chuyển lên">↑</button>
                                <button type="button" class="btn btn-sm move-down-btn" title="Chuyển xuống">↓</button>
                                <button type="button" class="btn btn-danger btn-sm remove-q-btn">Xóa câu</button>
                            </div>
                        </div>
                        <div class="grid-3">
                            <div class="form-group">
                                <label>Loại câu hỏi</label>
                                <select class="select q-type" name="q_<%= i %>_type">
                                    <option value="SINGLE_CHOICE" <%= q.type() == QuestionType.SINGLE_CHOICE ? "selected" : "" %>>Chọn 1 đáp án</option>
                                    <option value="TRUE_FALSE" <%= q.type() == QuestionType.TRUE_FALSE ? "selected" : "" %>>Đúng / Sai</option>
                                    <option value="MULTI_SELECT" <%= q.type() == QuestionType.MULTI_SELECT ? "selected" : "" %>>Chọn nhiều đáp án</option>
                                </select>
                            </div>
                            <div class="form-group">
                                <label>Thời gian (5-120 giây)</label>
                                <input type="number" class="input q-time" name="q_<%= i %>_time" min="5" max="120" value="<%= q.timeLimitSec() %>" required>
                            </div>
                            <div class="form-group">
                                <label>Điểm gốc (100-5000)</label>
                                <input type="number" class="input q-points" name="q_<%= i %>_points" min="100" max="5000" value="<%= q.basePoints() %>" required>
                            </div>
                        </div>
                        <div class="form-group">
                            <label>Nội dung câu hỏi</label>
                            <input type="text" class="input q-prompt" name="q_<%= i %>_prompt" maxlength="500" required value="<%= Html.attr(q.prompt()) %>">
                        </div>
                        <div class="grid-2 option-list">
                            <% for (int o = 0; o < 4; o++) {
                                QuestionOption opt = o < q.options().size() ? q.options().get(o) : null;
                                boolean hidden = isTf && o >= 2;
                                boolean checked = opt != null && opt.correct();
                            %>
                                <div class="card-subtle opt-row <%= checked ? "is-correct" : "" %>" data-opt-index="<%= o %>" style="<%= hidden ? "display:none;" : "" %>">
                                    <div class="row-between" style="margin-bottom:0.4rem;">
                                        <span class="badge"><%= (char) ('A' + o) %></span>
                                        <label style="margin:0;font-weight:500;cursor:pointer;">
                                            <input type="<%= isMulti ? "checkbox" : "radio" %>" class="q-correct"
                                                   name="q_<%= i %>_correct" value="<%= o %>"
                                                   <%= checked ? "checked" : "" %>> Đáp án đúng
                                        </label>
                                    </div>
                                    <input type="text" class="input q-opt" name="q_<%= i %>_opt_<%= o %>" maxlength="200"
                                           value="<%= opt != null ? Html.attr(opt.label()) : "" %>"
                                           placeholder="Nhập đáp án <%= (char) ('A' + o) %>">
                                </div>
                            <% } %>
                        </div>
                    </div>
                <% } %>
            <% } %>
        </div>

        <div class="sticky-bar row-between">
            <span class="muted">Tổng số câu: <strong id="stickyQuestionCount"><%= questions.isEmpty() ? 1 : questions.size() %></strong></span>
            <div class="row-actions">
                <button type="button" id="addQuestionBtn" class="btn">+ Thêm câu hỏi</button>
                <button type="submit" class="btn btn-primary">Lưu bộ câu hỏi</button>
            </div>
        </div>
    </form>
</main>
</body>
</html>
