<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<!DOCTYPE html>
<html lang="vi">
<head>
    <title>JarQuiz — Tham gia phòng thi trực tuyến</title>
    <%@ include file="/WEB-INF/views/fragments/head.jspf" %>
</head>
<body>
<%@ include file="/WEB-INF/views/fragments/navbar.jspf" %>
<main class="container page-stage">
    <div class="hero-split">
        <section>
            <h1 class="hero-title">Phiên thi trắc nghiệm trực tuyến theo thời gian thực</h1>
            <p class="muted" style="font-size:1.02rem;max-width:46ch;">
                Vào phòng nhanh bằng mã PIN 6 số. Theo dõi tiến độ cùng cả lớp và xem bảng xếp hạng khi kết thúc.
            </p>

            <div class="feature-list">
                <div class="feature-item">
                    <span class="feature-icon" aria-hidden="true">
                        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
                            <circle cx="12" cy="12" r="9"></circle>
                            <polyline points="12 7 12 12 15 14"></polyline>
                        </svg>
                    </span>
                    <div>
                        <strong>Đồng bộ trực tiếp theo thời gian thực</strong>
                        <p class="muted" style="margin:0.15rem 0 0;font-size:0.88rem;">Câu hỏi chuyển nối tiếp tự động theo nhịp, có thể tạm dừng khi cần.</p>
                    </div>
                </div>
                <div class="feature-item">
                    <span class="feature-icon" aria-hidden="true">
                        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
                            <path d="M9 11l3 3L22 4"></path>
                            <path d="M21 12v7a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h11"></path>
                        </svg>
                    </span>
                    <div>
                        <strong>Trắc nghiệm linh hoạt</strong>
                        <p class="muted" style="margin:0.15rem 0 0;font-size:0.88rem;">Hỗ trợ chọn một đáp án, Đúng/Sai và chọn nhiều đáp án.</p>
                    </div>
                </div>
                <div class="feature-item">
                    <span class="feature-icon" aria-hidden="true">
                        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
                            <path d="M3 3v18h18"></path>
                            <path d="M18 17V9M13 17V5M8 17v-3"></path>
                        </svg>
                    </span>
                    <div>
                        <strong>Tổng kết &amp; lưu báo cáo rõ ràng</strong>
                        <p class="muted" style="margin:0.15rem 0 0;font-size:0.88rem;">Công bố xếp hạng cuối phiên và thống kê tỉ lệ đúng từng câu.</p>
                    </div>
                </div>
            </div>
        </section>

        <section class="card">
            <h2 style="font-size:1.35rem;margin-bottom:0.35rem;">Tham gia phòng thi</h2>
            <p class="muted" style="margin-top:0;margin-bottom:1.25rem;font-size:0.92rem;">
                Nhập mã PIN do người tổ chức cung cấp
            </p>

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
                           placeholder="Nhập biệt danh"
                           value="<%= Html.attr((String) request.getAttribute("nickname")) %>">
                </div>
                <button type="submit" class="btn btn-primary btn-block">Vào phòng ngay</button>
            </form>
        </section>
    </div>
</main>
</body>
</html>
