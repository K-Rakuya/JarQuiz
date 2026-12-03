<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<!DOCTYPE html>
<html lang="vi">
<head>
    <title>Đăng ký tài khoản Host — JarQuiz</title>
    <%@ include file="/WEB-INF/views/fragments/head.jspf" %>
</head>
<body>
<%@ include file="/WEB-INF/views/fragments/navbar.jspf" %>
<main class="container container-narrow page-stage" style="padding-top:2.75rem;">
    <div class="card">
        <span class="badge badge-accent" style="margin-bottom:0.65rem;">Tạo mới</span>
        <h1>Đăng ký tài khoản Host</h1>
        <p class="muted" style="margin-bottom:1.25rem;">Dành cho giảng viên hoặc người tổ chức phòng thi trực tuyến.</p>

        <% String err = (String) request.getAttribute("error"); %>
        <% if (err != null && !err.isEmpty()) { %>
            <div class="alert alert-error"><%= Html.esc(err) %></div>
        <% } %>

        <form method="post" action="<%= request.getContextPath() %>/register">
            <div class="form-group">
                <label for="username">Tên đăng nhập (3-32 ký tự)</label>
                <input id="username" name="username" type="text" required minlength="3" maxlength="32" class="input"
                       placeholder="vd: giangvien_java"
                       value="<%= Html.attr((String) request.getAttribute("username")) %>">
            </div>
            <div class="form-group">
                <label for="displayName">Tên hiển thị</label>
                <input id="displayName" name="displayName" type="text" required maxlength="60" class="input"
                       placeholder="Ví dụ: Thầy Minh Khoa"
                       value="<%= Html.attr((String) request.getAttribute("displayName")) %>">
            </div>
            <div class="form-group">
                <label for="password">Mật khẩu (tối thiểu 6 ký tự)</label>
                <input id="password" name="password" type="password" required minlength="6" class="input">
            </div>
            <button type="submit" class="btn btn-primary btn-block">Tạo tài khoản</button>
        </form>

        <p class="muted" style="margin-top:1rem;font-size:0.9rem;text-align:center;">
            Đã có tài khoản? <a href="<%= request.getContextPath() %>/login">Đăng nhập</a>
        </p>
    </div>
</main>
</body>
</html>
