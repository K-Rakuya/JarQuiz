# JarQuiz

Ứng dụng web **Quiz Online thời gian thực theo phòng** viết bằng **Java 21 thuần** (hạn chế tối đa thư viện ngoài), lưu trữ **SQLite qua JDBC**, giao diện **JSP + Servlet + Async Long-Polling / SSE** chạy trên **Embedded Tomcat 10.1**.

## Thành viên thực hiện

| Thành viên | Email | Phạm vi chính |
|---|---|---|
| **Nguyen Van Mung** | `nguyenmung.kesach@gmail.com` | Nhóm trưởng: Gradle, `storage` (SQLite WAL & schema), `account` (PBKDF2), `report` (thống kê & CSV), Async Long-Polling qua proxy |
| **thanhb24050009** | `thanhb2405009@student.ctu.edu.vn` | Lõi nghiệp vụ & đa luồng: `quiz` (CRUD, kiểm tra dữ liệu, JSON/CSV codec), `live` (máy trạng thái phòng thi, tự chuyển câu, tạm dừng, tính điểm & stress test) |
| **Hanhkkmk** | `anhb2404973@student.ctu.edu.vn` | Giao diện Web & bảo mật: `web` (Embedded Tomcat, 7 Servlets, CSRF/XSS), 9 trang JSP + CSS/JS, hiệu ứng chuyển cảnh, Light/Dark toggle & kiểm thử E2E |

## Tính năng chính

- **Quản lý bộ câu hỏi**: hỗ trợ 3 dạng (`SINGLE_CHOICE`, `TRUE_FALSE`, `MULTI_SELECT`), kèm Import/Export **JSON** và **CSV (RFC-4180, UTF-8 BOM)**.
- **Phòng thi thời gian thực**: tham gia nhanh qua **mã PIN 6 số**; luồng câu hỏi chạy nối tiếp tự động (`LOBBY -> QUESTION -> REVEAL -> câu tiếp -> FINISHED`), Host có thể **Tạm dừng / Tiếp tục** giữa phiên mà không làm giảm điểm tốc độ.
- **Tính điểm & xếp hạng**: thưởng tốc độ trả lời, cộng dồn chuỗi trả lời đúng (`streak`), xếp hạng tổng kết cuối phiên và lưu lịch sử chi tiết ra SQLite / file CSV.
- **Giao diện sạch, phản hồi nhanh**: thiết kế phẳng tông màu lạnh, hỗ trợ chuyển nhanh Sáng/Tối và tương thích chạy sau reverse proxy / Cloudflare Tunnel.

## Cách chạy & kiểm thử

```bash
# Chạy toàn bộ test (Unit, Stress 60 luồng, Security, E2E)
./gradlew clean test

# Khởi chạy ứng dụng web (mặc định http://localhost:8080, DB ./data/jarquiz.db)
./gradlew run

# Đóng gói bản phân phối độc lập
./gradlew installDist
./build/install/JarQuiz/bin/JarQuiz --port=8080 --db=./data/jarquiz.db
```

- **Tài khoản Host mặc định**: `host` / `host123` (tự tạo lần đầu cùng bộ câu hỏi mẫu).
- **Người chơi**: truy cập `http://localhost:8080/`, nhập mã PIN 6 số và biệt danh để vào phòng.
