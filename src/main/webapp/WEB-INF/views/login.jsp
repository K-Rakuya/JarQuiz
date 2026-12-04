<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<!DOCTYPE html>
<html lang="vi">
<head>
    <title>Đăng nhập Host — JarQuiz</title>
    <%@ include file="/WEB-INF/views/fragments/head.jspf" %>
</head>
<body>
<%@ include file="/WEB-INF/views/fragments/navbar.jspf" %>
<main class="container container-narrow page-stage" style="padding-top:2.75rem;">
    <div class="card">
        <h1>Đăng nhập Host</h1>
        <p class="muted" style="margin-bottom:1.25rem;">Quản lý bộ câu hỏi, điều phối phòng thi và xem báo cáo phiên.</p>

        <% String err = (String) request.getAttribute("error"); %>
        <% if (err != null && !err.isEmpty()) { %>
            <div class="alert alert-error"><%= Html.esc(err) %></div>
        <% } %>

        <form method="post" action="<%= request.getContextPath() %>/login">
            <div class="form-group">
                <label for="username">Tên đăng nhập</label>
                <input id="username" name="username" type="text" required class="input"
                       value="<%= Html.attr((String) request.getAttribute("username")) %>">
            </div>
            <div class="form-group">
                <label for="password">Mật khẩu</label>
                <input id="password" name="password" type="password" required class="input">
            </div>
            <button type="submit" class="btn btn-primary btn-block">Đăng nhập</button>
        </form>

        <p class="muted" style="margin-top:1.15rem;font-size:0.9rem;text-align:center;">
            Chưa có tài khoản? <a href="<%= request.getContextPath() %>/register">Đăng ký ngay</a>
        </p>
    </div>
</main>
</body>
</html>
