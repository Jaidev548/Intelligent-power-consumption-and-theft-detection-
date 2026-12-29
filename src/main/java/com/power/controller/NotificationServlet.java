package com.power.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.power.dao.NotificationDAO;
import com.power.util.JsonUtil;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.*;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

@WebServlet("/api/notifications/*")
public class NotificationServlet extends HttpServlet {

    private final NotificationDAO notificationDAO = new NotificationDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        try {
            HttpSession session = req.getSession(false);
            int userId = (Integer) session.getAttribute("userId");
            String role = (String) session.getAttribute("role");

            Map<String, Object> data = new LinkedHashMap<>();
            data.put("notifications", notificationDAO.findForUser(userId, role, 30));
            data.put("unreadCount", notificationDAO.countUnread(userId, role));
            JsonUtil.sendSuccess(resp, "Notifications loaded", data);
        } catch (Exception e) {
            e.printStackTrace();
            JsonUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, e.getMessage());
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String path = req.getPathInfo() == null ? "" : req.getPathInfo();
        if (!"/read".equals(path)) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Unknown notification endpoint.");
            return;
        }
        try {
            HttpSession session = req.getSession(false);
            int userId = (Integer) session.getAttribute("userId");
            String role = (String) session.getAttribute("role");
            JsonNode body = JsonUtil.readBody(req);

            if (body.path("all").asBoolean(false)) {
                notificationDAO.markAllRead(userId, role);
            } else {
                int id = body.path("id").asInt(0);
                if (id > 0) notificationDAO.markRead(id, userId, role);
            }
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("unreadCount", notificationDAO.countUnread(userId, role));
            JsonUtil.sendSuccess(resp, "Notifications updated", data);
        } catch (Exception e) {
            e.printStackTrace();
            JsonUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, e.getMessage());
        }
    }
}
