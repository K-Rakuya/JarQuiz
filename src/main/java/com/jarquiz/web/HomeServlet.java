package com.jarquiz.web;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;

final class HomeServlet extends HttpServlet {
    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        SessionAuth.prepareUtf8(req, resp);
        req.setAttribute("hostDisplayName", SessionAuth.currentHostName(req));
        req.setAttribute("loggedIn", SessionAuth.currentHostId(req) != null);
        if (SessionAuth.currentHostId(req) != null) {
            req.setAttribute("csrfToken", SessionAuth.ensureCsrfToken(req));
        }
        req.getRequestDispatcher("/WEB-INF/views/home.jsp").forward(req, resp);
    }
}
