package com.power.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.power.dao.ActivityLogDAO;
import com.power.dao.CustomerDAO;
import com.power.dao.MeterDAO;
import com.power.dao.NotificationDAO;
import com.power.dao.TariffDAO;
import com.power.dao.TheftAlertDAO;
import com.power.model.Customer;
import com.power.model.Notification;
import com.power.model.TheftAlert;
import com.power.util.JsonUtil;
import com.power.util.ValidationUtil;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.*;
import java.io.IOException;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@WebServlet("/api/admin/theft")
public class TheftAlertServlet extends HttpServlet {

    private static final List<String> VALID_STATUSES = Arrays.asList(
            "Normal", "Suspicious", "Under Investigation", "Confirmed", "Resolved"
    );

    private final TheftAlertDAO alertDAO = new TheftAlertDAO();
    private final MeterDAO meterDAO = new MeterDAO();
    private final CustomerDAO customerDAO = new CustomerDAO();
    private final NotificationDAO notificationDAO = new NotificationDAO();
    private final TariffDAO tariffDAO = new TariffDAO();
    private final ActivityLogDAO logDAO = new ActivityLogDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        try {
            String status = req.getParameter("status");
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("alerts", alertDAO.findAll(status));
            data.put("breakdown", alertDAO.getBreakdownByStatus());
            data.put("thresholds", tariffDAO.findAll());
            JsonUtil.sendSuccess(resp, "Theft alerts loaded", data);
        } catch (Exception e) {
            e.printStackTrace();
            JsonUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, e.getMessage());
        }
    }

    @Override
    protected void doPut(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        try {
            JsonNode body = JsonUtil.readBody(req);
            int id = body.path("id").asInt(0);
            String newStatus = ValidationUtil.cleanRaw(body.path("investigationStatus").asText(""));
            String remarks = ValidationUtil.sanitize(body.path("adminRemarks").asText(""));

            TheftAlert existing = alertDAO.findById(id);
            if (existing == null) {
                JsonUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Theft alert not found.");
                return;
            }
            if (!VALID_STATUSES.contains(newStatus)) {
                JsonUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid investigation status.");
                return;
            }

            alertDAO.updateInvestigation(id, newStatus, remarks);

            if ("Normal".equals(newStatus) || "Resolved".equals(newStatus)) {
                meterDAO.updateStatus(existing.getMeterId(), "ACTIVE");
            } else if ("Confirmed".equals(newStatus) || "Under Investigation".equals(newStatus)) {
                meterDAO.updateStatus(existing.getMeterId(), "SUSPICIOUS");
            }

            if (existing.getCustomerId() != null) {
                Customer c = customerDAO.findById(existing.getCustomerId());
                if (c != null && c.getUserId() != null) {
                    Notification n = new Notification();
                    n.setUserId(c.getUserId());
                    n.setTargetRole("CUSTOMER");
                    n.setCategory("THEFT");
                    n.setTitle("Investigation Status Update: " + existing.getMeterCode());
                    n.setMessage("Alert #" + id + " (" + existing.getDetectionType() + ") is now marked '" + newStatus + "'. "
                            + (remarks.isEmpty() ? "" : "Remarks: " + remarks));
                    n.setSeverity("Confirmed".equals(newStatus) ? "CRITICAL" : "INFO");
                    n.setRead(false);
                    notificationDAO.insert(n);
                }
            }

            HttpSession session = req.getSession(false);
            logDAO.log((Integer) session.getAttribute("userId"), (String) session.getAttribute("fullName"),
                    "THEFT_INVESTIGATION", existing.getMeterCode(),
                    "Updated alert #" + id + " to '" + newStatus + "' (" + remarks + ")");

            JsonUtil.sendSuccess(resp, "Investigation status updated.", alertDAO.findById(id));
        } catch (Exception e) {
            e.printStackTrace();
            JsonUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, e.getMessage());
        }
    }
}
