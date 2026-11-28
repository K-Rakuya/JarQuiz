package com.jarquiz.web;

import com.jarquiz.quiz.QuestionType;
import com.jarquiz.quiz.Quiz;
import com.jarquiz.quiz.QuizDraft;
import com.jarquiz.quiz.QuizDraft.OptionDraft;
import com.jarquiz.quiz.QuizDraft.QuestionDraft;
import com.jarquiz.quiz.QuizException;
import com.jarquiz.quiz.QuizLibrary;
import com.jarquiz.quiz.QuizSummary;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.Part;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

final class QuizServlet extends HttpServlet {
    private static final int MAX_IMPORT_BYTES = 1_048_576;
    private final QuizLibrary quizLibrary;

    QuizServlet(QuizLibrary quizLibrary) {
        this.quizLibrary = quizLibrary;
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        SessionAuth.prepareUtf8(req, resp);
        Long hostId = SessionAuth.requireHostId(req, resp);
        if (hostId == null) {
            return;
        }

        String servletPath = req.getServletPath();
        String pathInfo = req.getPathInfo();

        if ("/host/dashboard".equals(servletPath)) {
            List<QuizSummary> quizzes = quizLibrary.listByHost(hostId);
            req.setAttribute("quizzes", quizzes);
            req.setAttribute("flashError", req.getParameter("error"));
            req.setAttribute("flashSuccess", req.getParameter("ok"));
            req.getRequestDispatcher("/WEB-INF/views/dashboard.jsp").forward(req, resp);
            return;
        }

        if ("/new".equals(pathInfo)) {
            req.setAttribute("quiz", null);
            req.getRequestDispatcher("/WEB-INF/views/quiz-editor.jsp").forward(req, resp);
            return;
        }

        if (pathInfo != null && pathInfo.endsWith("/edit")) {
            long quizId = parseIdSegment(pathInfo, "/edit");
            Optional<Quiz> quiz = quizId > 0 ? quizLibrary.findByIdForHost(quizId, hostId) : Optional.empty();
            if (quiz.isEmpty()) {
                resp.sendError(HttpServletResponse.SC_NOT_FOUND);
                return;
            }
            req.setAttribute("quiz", quiz.get());
            req.getRequestDispatcher("/WEB-INF/views/quiz-editor.jsp").forward(req, resp);
            return;
        }

        if (pathInfo != null && pathInfo.endsWith("/export")) {
            long quizId = parseIdSegment(pathInfo, "/export");
            if (quizId <= 0) {
                resp.sendError(HttpServletResponse.SC_NOT_FOUND);
                return;
            }
            handleExport(req, resp, hostId, quizId);
            return;
        }

        resp.sendError(HttpServletResponse.SC_NOT_FOUND);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        SessionAuth.prepareUtf8(req, resp);
        Long hostId = SessionAuth.requireHostId(req, resp);
        if (hostId == null || !SessionAuth.verifyCsrf(req, resp)) {
            return;
        }

        String pathInfo = req.getPathInfo();
        if ("/save".equals(pathInfo)) {
            handleSave(req, resp, hostId);
            return;
        }
        if ("/import".equals(pathInfo)) {
            handleImport(req, resp, hostId);
            return;
        }
        if (pathInfo != null && pathInfo.endsWith("/delete")) {
            long quizId = parseIdSegment(pathInfo, "/delete");
            if (quizId <= 0) {
                resp.sendError(HttpServletResponse.SC_NOT_FOUND);
                return;
            }
            try {
                quizLibrary.delete(quizId, hostId);
                resp.sendRedirect(req.getContextPath() + "/host/dashboard?ok=deleted");
            } catch (QuizException e) {
                resp.sendError(HttpServletResponse.SC_NOT_FOUND);
            }
            return;
        }
        resp.sendError(HttpServletResponse.SC_NOT_FOUND);
    }

    private void handleSave(HttpServletRequest req, HttpServletResponse resp, long hostId) throws ServletException, IOException {
        try {
            QuizDraft draft = parseDraftFromRequest(req);
            quizLibrary.save(hostId, draft);
            resp.sendRedirect(req.getContextPath() + "/host/dashboard?ok=saved");
        } catch (QuizException | IllegalArgumentException e) {
            req.setAttribute("error", e.getMessage());
            String idRaw = req.getParameter("quizId");
            if (idRaw != null && !idRaw.isBlank()) {
                long qId = parsePositiveLong(idRaw);
                quizLibrary.findByIdForHost(qId, hostId).ifPresent(q -> req.setAttribute("quiz", q));
            }
            req.getRequestDispatcher("/WEB-INF/views/quiz-editor.jsp").forward(req, resp);
        }
    }

    private void handleImport(HttpServletRequest req, HttpServletResponse resp, long hostId) throws IOException, ServletException {
        String format = req.getParameter("format");
        String title = req.getParameter("title");
        String description = req.getParameter("description");
        String rawText = req.getParameter("content");

        try {
            String content = readUploadedOrText(req, rawText);
            if ("csv".equalsIgnoreCase(format)) {
                quizLibrary.importCsv(hostId, title, description, content);
            } else {
                quizLibrary.importJson(hostId, content);
            }
            resp.sendRedirect(req.getContextPath() + "/host/dashboard?ok=imported");
        } catch (QuizException e) {
            req.setAttribute("quizzes", quizLibrary.listByHost(hostId));
            req.setAttribute("importError", e.getMessage());
            req.getRequestDispatcher("/WEB-INF/views/dashboard.jsp").forward(req, resp);
        }
    }

    private void handleExport(HttpServletRequest req, HttpServletResponse resp, long hostId, long quizId) throws IOException {
        String format = req.getParameter("format");
        try {
            if ("csv".equalsIgnoreCase(format)) {
                String csv = quizLibrary.exportCsv(quizId, hostId);
                resp.setContentType("text/csv; charset=UTF-8");
                resp.setHeader("Content-Disposition", "attachment; filename=\"quiz-" + quizId + ".csv\"");
                resp.getWriter().write(csv);
            } else {
                String json = quizLibrary.exportJson(quizId, hostId);
                resp.setContentType("application/json; charset=UTF-8");
                resp.setHeader("Content-Disposition", "attachment; filename=\"quiz-" + quizId + ".json\"");
                resp.getWriter().write(json);
            }
        } catch (QuizException e) {
            resp.sendError(HttpServletResponse.SC_NOT_FOUND);
        }
    }

    private static String readUploadedOrText(HttpServletRequest req, String fallbackText) throws IOException, ServletException {
        String contentType = req.getContentType();
        if (contentType != null && contentType.toLowerCase().startsWith("multipart/form-data")) {
            Part filePart = req.getPart("file");
            if (filePart != null && filePart.getSize() > 0) {
                if (filePart.getSize() > MAX_IMPORT_BYTES) {
                    throw new QuizException("Tệp tải lên vượt quá 1 MB");
                }
                byte[] bytes = filePart.getInputStream().readAllBytes();
                return new String(bytes, StandardCharsets.UTF_8);
            }
        }
        return fallbackText == null ? "" : fallbackText;
    }

    private static QuizDraft parseDraftFromRequest(HttpServletRequest req) {
        String idParam = req.getParameter("quizId");
        Long quizId = (idParam == null || idParam.isBlank()) ? null : parsePositiveLong(idParam);
        String title = req.getParameter("title");
        String description = req.getParameter("description");
        int count = parseInt(req.getParameter("questionCount"), 0);
        if (count <= 0 || count > 100) {
            throw new QuizException("Số lượng câu hỏi phải từ 1 đến 100");
        }

        List<QuestionDraft> questions = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            String prefix = "q_" + i + "_";
            String typeRaw = req.getParameter(prefix + "type");
            if (typeRaw == null) {
                throw new QuizException("Thiếu loại câu hỏi cho câu " + (i + 1));
            }
            QuestionType type = QuestionType.valueOf(typeRaw.trim());
            String prompt = req.getParameter(prefix + "prompt");
            int timeSec = parseInt(req.getParameter(prefix + "time"), 20);
            int basePoints = parseInt(req.getParameter(prefix + "points"), 1000);

            String[] correctValues = req.getParameterValues(prefix + "correct");
            Set<Integer> correctSet = new HashSet<>();
            if (correctValues != null) {
                for (String cv : correctValues) {
                    correctSet.add(parseInt(cv, -1));
                }
            }

            int maxOpts = type == QuestionType.TRUE_FALSE ? 2 : 4;
            List<OptionDraft> options = new ArrayList<>();
            for (int o = 0; o < maxOpts; o++) {
                String label = req.getParameter(prefix + "opt_" + o);
                if (label != null && !label.trim().isEmpty()) {
                    options.add(new OptionDraft(label, correctSet.contains(o)));
                }
            }
            questions.add(new QuestionDraft(type, prompt, timeSec, basePoints, options));
        }
        return new QuizDraft(quizId, title, description, questions);
    }

    private static long parseIdSegment(String pathInfo, String suffix) {
        if (!pathInfo.startsWith("/") || !pathInfo.endsWith(suffix)) {
            return -1;
        }
        String raw = pathInfo.substring(1, pathInfo.length() - suffix.length());
        return parsePositiveLong(raw);
    }

    private static long parsePositiveLong(String raw) {
        try {
            long val = Long.parseLong(raw);
            return val > 0 ? val : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static int parseInt(String raw, int fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
