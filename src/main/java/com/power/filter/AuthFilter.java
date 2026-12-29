package com.power.filter;

import com.power.util.JsonUtil;

import javax.servlet.*;
import javax.servlet.annotation.WebFilter;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import java.io.IOException;

/**
 * Role-based access control filter protecting admin and customer pages and APIs.
 */
@WebFilter("/*")
public class AuthFilter implements Filter {

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest req = (HttpServletRequest) request;
        HttpServletResponse resp = (HttpServletResponse) response;

        String ctx = req.getContextPath();
        String uri = req.getRequestURI();
        String path = uri.substring(ctx.length());

        // Allow public pages, static assets, and auth APIs
        if (path.equals("/") || path.equals("/index.html") || path.equals("/login.html")
                || path.equals("/register.html") || path.startsWith("/assets/")
                || path.startsWith("/api/auth/") || path.equals("/api/health")) {
            chain.doFilter(request, response);
            return;
        }

        HttpSession session = req.getSession(false);
        Integer userId = session == null ? null : (Integer) session.getAttribute("userId");
        String role = session == null ? null : (String) session.getAttribute("role");

        boolean isApi = path.startsWith("/api/");
        if (userId == null || role == null) {
            if (isApi) {
                JsonUtil.sendError(resp, HttpServletResponse.SC_UNAUTHORIZED, "Authentication required.");
            } else {
                resp.sendRedirect(ctx + "/login.html");
            }
            return;
        }

        if ((path.startsWith("/admin/") || path.startsWith("/api/admin/")) && !"ADMIN".equalsIgnoreCase(role)) {
            if (isApi) {
                JsonUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN, "Admin access required.");
            } else {
                resp.sendRedirect(ctx + "/customer/dashboard.html");
            }
            return;
        }

        if ((path.startsWith("/customer/") || path.startsWith("/api/customer/"))
                && !"CUSTOMER".equalsIgnoreCase(role) && !"ADMIN".equalsIgnoreCase(role)) {
            if (isApi) {
                JsonUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN, "Customer access required.");
            } else {
                resp.sendRedirect(ctx + "/login.html");
            }
            return;
        }

        chain.doFilter(request, response);
    }
}
