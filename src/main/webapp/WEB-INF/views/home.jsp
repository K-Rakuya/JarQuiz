<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<!DOCTYPE html>
<html lang="vi">
<head>
    <title>JarQuiz — Tham gia phòng thi trực tuyến</title>
    <%@ include file="/WEB-INF/views/fragments/head.jspf" %>
</head>
<body>
<%@ include file="/WEB-INF/views/fragments/navbar.jspf" %>
<main class="container container-narrow" style="padding-top:3rem;">
    <div class="card">
        <h1 style="text-align:center;">Tham gia phòng thi</h1>
        <p class="muted" style="text-align:center;margin-bottom:1.5rem;">Nhập mã PIN 6 số do giảng viên hoặc người tổ chức cung cấp</p>

        <% String err = (String) request.getAttribute("error"); %>
        <% if (err != null && !err.isEmpty()) { %>
            <div class="alert alert-error"><%= Html.esc(err) %></div>
        <% } %>

        <form method="post" action="<%= request.getContextPath() %>/play/join">
            <div class="form-group">
                <label for="pin">Mã PIN phòng thi</label>
                <input id="pin" name="pin" type="text" inputmode="numeric" maxlength="6" pattern="[0-9]{6}" required
                       class="input pin-input mono" placeholder="000000"
                       value="<%= Html.attr((String) request.getAttribute("pin")) %>">
            </div>
            <div class="form-group">
                <label for="nickname">Biệt danh của bạn</label>
                <input id="nickname" name="nickname" type="text" maxlength="24" required class="input"
                       placeholder="Ví dụ: Minh Anh"
                       value="<%= Html.attr((String) request.getAttribute("nickname")) %>">
            </div>
            <button type="submit" class="btn btn-primary btn-block">Vào phòng ngay</button>
        </form>
    </div>

    <p class="muted" style="text-align:center;margin-top:1.25rem;font-size:0.9rem;">
        Bạn muốn tổ chức phòng thi? <a href="<%= request.getContextPath() %>/login">Đăng nhập Host</a> hoặc <a href="<%= request.getContextPath() %>/register">Tạo tài khoản</a>.
    </p>
</main>
</body>
</html>
