package com.jarquiz.quiz;

import com.jarquiz.quiz.QuizDraft.OptionDraft;
import com.jarquiz.quiz.QuizDraft.QuestionDraft;

import java.util.List;

final class SampleQuizFactory {
    private SampleQuizFactory() {
    }

    static QuizDraft createSampleDraft() {
        return new QuizDraft(
            null,
            "Kiến thức Java & Mạng máy tính",
            "Ôn tập kiến thức cốt lõi về lập trình Java, đồng bộ đa luồng và giao thức mạng.",
            List.of(
                new QuestionDraft(
                    QuestionType.SINGLE_CHOICE,
                    "Từ khóa nào trong Java dùng để khóa truy cập đồng thời vào một khối lệnh?",
                    20,
                    1000,
                    List.of(
                        new OptionDraft("synchronized", true),
                        new OptionDraft("volatile", false),
                        new OptionDraft("transient", false),
                        new OptionDraft("instanceof", false)
                    )
                ),
                new QuestionDraft(
                    QuestionType.TRUE_FALSE,
                    "Chế độ WAL của SQLite cho phép nhiều luồng đọc song song khi có một kết nối ghi.",
                    15,
                    1000,
                    List.of(
                        new OptionDraft("Đúng", true),
                        new OptionDraft("Sai", false)
                    )
                ),
                new QuestionDraft(
                    QuestionType.MULTI_SELECT,
                    "Những lớp nào sau đây thuộc gói java.util.concurrent?",
                    25,
                    1200,
                    List.of(
                        new OptionDraft("ConcurrentHashMap", true),
                        new OptionDraft("ArrayList", false),
                        new OptionDraft("ScheduledExecutorService", true),
                        new OptionDraft("StringBuilder", false)
                    )
                ),
                new QuestionDraft(
                    QuestionType.SINGLE_CHOICE,
                    "Giao thức nào dùng chuẩn HTTP một chiều để server đẩy sự kiện liên tục xuống trình duyệt?",
                    20,
                    1000,
                    List.of(
                        new OptionDraft("Server-Sent Events (SSE)", true),
                        new OptionDraft("UDP Broadcast", false),
                        new OptionDraft("FTP Passive", false),
                        new OptionDraft("SMTP", false)
                    )
                ),
                new QuestionDraft(
                    QuestionType.TRUE_FALSE,
                    "Mã hóa mật khẩu bằng SHA-256 không cần salt vẫn an toàn ngang bằng PBKDF2.",
                    15,
                    1000,
                    List.of(
                        new OptionDraft("Đúng", false),
                        new OptionDraft("Sai", true)
                    )
                ),
                new QuestionDraft(
                    QuestionType.MULTI_SELECT,
                    "Các đặc trưng nào đúng với HTTP Cookie có cờ HttpOnly?",
                    25,
                    1200,
                    List.of(
                        new OptionDraft("JavaScript phía client không đọc được qua document.cookie", true),
                        new OptionDraft("Trình duyệt tự gửi kèm trong request hợp lệ tới server", true),
                        new OptionDraft("Tự động mã hóa toàn bộ nội dung trang HTML", false),
                        new OptionDraft("Chỉ dùng được trên giao thức FTP", false)
                    )
                )
            )
        );
    }
}
