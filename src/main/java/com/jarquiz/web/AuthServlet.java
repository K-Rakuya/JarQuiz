package com.jarquiz.web;

import com.jarquiz.account.AccountStore;
import com.jarquiz.account.AuthException;
import com.jarquiz.account.HostAccount;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;

final class AuthServlet extends HttpServlet {
    private final AccountStore accountStore;

    AuthServlet(AccountStore accountStore) {
        this.accountStore = accountStore;
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        SessionAuth.prepareUtf8(req, resp);
        String path = req.getServletPath();
        if ("/register".equals(path)) {
            req.getRequestDispatcher("/WEB-INF/views/register.jsp").forward(req, resp);
            return;
        }
        if ("/login".equals(path)) {
            if (SessionAuth.currentHostId(req) != null) {
                resp.sendRedirect(req.getContextPath() + "/host/dashboard");
                return;
            }
            req.getRequestDispatcher("/WEB-INF/views/login.jsp").forward(req, resp);
            return;
        }
        resp.sendError(HttpServletResponse.SC_NOT_FOUND);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        SessionAuth.prepareUtf8(req, resp);
        String path = req.getServletPath();
        switch (path) {
            case "/login" -> handleLogin(req, resp);
            case "/register" -> handleRegister(req, resp);
            case "/logout" -> handleLogout(req, resp);
            default -> resp.sendError(HttpServletResponse.SC_NOT_FOUND);
        }
    }

    private void handleLogin(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        String username = req.getParameter("username");
        String password = req.getParameter("password");
        try {
            HostAccount account = accountStore.authenticate(username, password);
            SessionAuth.loginHost(req, account);
            resp.sendRedirect(req.getContextPath() + "/host/dashboard");
        } catch (AuthException e) {
            req.setAttribute("error", e.getMessage());
            req.setAttribute("username", username == null ? "" : username);
            req.getRequestDispatcher("/WEB-INF/views/login.jsp").forward(req, resp);
        }
    }

    private void handleRegister(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        String username = req.getParameter("username");
        String displayName = req.getParameter("displayName");
        String password = req.getParameter("password");
        try {
            HostAccount account = accountStore.register(username, displayName, password);
            SessionAuth.loginHost(req, account);
            resp.sendRedirect(req.getContextPath() + "/host/dashboard");
        } catch (AuthException e) {
            req.setAttribute("error", e.getMessage());
            req.setAttribute("username", username == null ? "" : username);
            req.setAttribute("displayName", displayName == null ? "" : displayName);
            req.getRequestDispatcher("/WEB-INF/views/register.jsp").forward(req, resp);
        }
    }

    private void handleLogout(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (SessionAuth.currentHostId(req) != null && !SessionAuth.verifyCsrf(req, resp)) {
            return;
        }
        SessionAuth.logoutHost(req);
        resp.sendRedirect(req.getContextPath() + "/");
    }
}
