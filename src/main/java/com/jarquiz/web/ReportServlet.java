package com.jarquiz.web;

import com.jarquiz.report.ReportArchive;
import com.jarquiz.report.SessionReportDetail;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.util.Optional;

final class ReportServlet extends HttpServlet {
    private final ReportArchive reportArchive;

    ReportServlet(ReportArchive reportArchive) {
        this.reportArchive = reportArchive;
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        SessionAuth.prepareUtf8(req, resp);
        Long hostId = SessionAuth.requireHostId(req, resp);
        if (hostId == null) {
            return;
        }

        String pathInfo = req.getPathInfo();
        if (pathInfo == null || "/".equals(pathInfo)) {
            req.setAttribute("reports", reportArchive.listByHost(hostId));
            req.getRequestDispatcher("/WEB-INF/views/reports.jsp").forward(req, resp);
            return;
        }

        if (pathInfo.endsWith("/export.csv")) {
            long sessionId = parseSessionId(pathInfo.substring(1, pathInfo.length() - "/export.csv".length()));
            Optional<String> csv = sessionId > 0 ? reportArchive.exportCsvForHost(sessionId, hostId) : Optional.empty();
            if (csv.isEmpty()) {
                resp.sendError(HttpServletResponse.SC_NOT_FOUND);
                return;
            }
            resp.setContentType("text/csv; charset=UTF-8");
            resp.setHeader("Content-Disposition", "attachment; filename=\"report-" + sessionId + ".csv\"");
            resp.getWriter().write(csv.get());
            return;
        }

        long sessionId = parseSessionId(pathInfo.substring(1));
        Optional<SessionReportDetail> detail = sessionId > 0
            ? reportArchive.findDetailForHost(sessionId, hostId)
            : Optional.empty();
        if (detail.isEmpty()) {
            resp.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        req.setAttribute("detail", detail.get());
        req.getRequestDispatcher("/WEB-INF/views/report-detail.jsp").forward(req, resp);
    }

    private static long parseSessionId(String raw) {
        try {
            long val = Long.parseLong(raw);
            return val > 0 ? val : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
