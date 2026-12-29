package com.power.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.power.dao.ActivityLogDAO;
import com.power.dao.MeterDAO;
import com.power.dao.MeterReadingDAO;
import com.power.dao.TheftAlertDAO;
import com.power.model.Meter;
import com.power.util.JsonUtil;
import com.power.util.ValidationUtil;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.*;
import java.io.IOException;
import java.sql.Date;
import java.util.LinkedHashMap;
import java.util.Map;

@WebServlet("/api/admin/meters")
public class MeterManagementServlet extends HttpServlet {

    private final MeterDAO meterDAO = new MeterDAO();
    private final MeterReadingDAO readingDAO = new MeterReadingDAO();
    private final TheftAlertDAO alertDAO = new TheftAlertDAO();
    private final ActivityLogDAO logDAO = new ActivityLogDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        try {
            String idParam = req.getParameter("id");
            if (idParam != null && !idParam.trim().isEmpty()) {
                int id = ValidationUtil.parseInt(idParam, 0);
                Meter m = meterDAO.findById(id);
                if (m == null) {
                    JsonUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Meter not found.");
                    return;
                }
                Map<String, Object> detail = new LinkedHashMap<>();
                detail.put("meter", m);
                detail.put("readings", readingDAO.findRecent(id, 30));
                if (m.getCustomerId() != null) {
                    detail.put("alerts", alertDAO.findByCustomerId(m.getCustomerId()));
                }
                JsonUtil.sendSuccess(resp, "Meter history loaded", detail);
                return;
            }
            String status = req.getParameter("status");
            String search = req.getParameter("search");
            JsonUtil.sendSuccess(resp, "Meters loaded", meterDAO.findAll(status, search));
        } catch (Exception e) {
            e.printStackTrace();
            JsonUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, e.getMessage());
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        try {
            JsonNode body = JsonUtil.readBody(req);
            String meterCode = ValidationUtil.cleanRaw(body.path("meterCode").asText(""));
            if (meterCode.isEmpty()) meterCode = meterDAO.generateNextCode();
            String meterType = ValidationUtil.cleanRaw(body.path("meterType").asText("RESIDENTIAL")).toUpperCase();
            String location = ValidationUtil.sanitize(body.path("location").asText("Smart Grid Feeder"));
            int customerId = body.path("customerId").asInt(0);
            double nominalVoltage = body.path("nominalVoltage").asDouble("INDUSTRIAL".equals(meterType) ? 415.0 : 230.0);
            double maxLoadKw = body.path("maxLoadKw").asDouble("INDUSTRIAL".equals(meterType) ? 60.0 : 10.0);

            Meter m = new Meter();
            m.setMeterCode(meterCode);
            m.setCustomerId(customerId > 0 ? customerId : null);
            m.setMeterType(meterType);
            m.setLocation(location);
            m.setNominalVoltage(nominalVoltage);
            m.setMaxLoadKw(maxLoadKw);
            m.setCurrentReadingKwh(body.path("initialReading").asDouble(0.0));
            m.setLastVoltage(nominalVoltage);
            m.setLastCurrent(0.0);
            m.setStatus(customerId > 0 ? "ACTIVE" : "INACTIVE");
            m.setInstalledAt(new Date(System.currentTimeMillis()));

            int id = meterDAO.createMeter(m);

            HttpSession session = req.getSession(false);
            logDAO.log((Integer) session.getAttribute("userId"), (String) session.getAttribute("fullName"),
                    "METER_REGISTER", meterCode, "Registered smart meter (" + meterType + ") at " + location);

            JsonUtil.sendSuccess(resp, "Smart meter registered.", meterDAO.findById(id));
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
            Meter existing = meterDAO.findById(id);
            if (existing == null) {
                JsonUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Meter not found.");
                return;
            }
            if (body.has("action") && "status".equalsIgnoreCase(body.path("action").asText())) {
                String status = ValidationUtil.cleanRaw(body.path("status").asText("ACTIVE")).toUpperCase();
                meterDAO.updateStatus(id, status);
                HttpSession session = req.getSession(false);
                logDAO.log((Integer) session.getAttribute("userId"), (String) session.getAttribute("fullName"),
                        "METER_STATUS", existing.getMeterCode(), "Changed meter status to " + status);
                JsonUtil.sendSuccess(resp, "Meter status updated to " + status, meterDAO.findById(id));
                return;
            }

            existing.setMeterCode(ValidationUtil.cleanRaw(body.path("meterCode").asText(existing.getMeterCode())));
            existing.setMeterType(ValidationUtil.cleanRaw(body.path("meterType").asText(existing.getMeterType())).toUpperCase());
            existing.setLocation(ValidationUtil.sanitize(body.path("location").asText(existing.getLocation())));
            existing.setNominalVoltage(body.path("nominalVoltage").asDouble(existing.getNominalVoltage()));
            existing.setMaxLoadKw(body.path("maxLoadKw").asDouble(existing.getMaxLoadKw()));
            existing.setStatus(ValidationUtil.cleanRaw(body.path("status").asText(existing.getStatus())).toUpperCase());
            if (body.has("customerId")) {
                int cid = body.path("customerId").asInt(0);
                existing.setCustomerId(cid > 0 ? cid : null);
            }
            meterDAO.updateMeter(existing);

            HttpSession session = req.getSession(false);
            logDAO.log((Integer) session.getAttribute("userId"), (String) session.getAttribute("fullName"),
                    "METER_UPDATE", existing.getMeterCode(), "Updated meter configuration & assignment.");

            JsonUtil.sendSuccess(resp, "Meter updated successfully.", meterDAO.findById(id));
        } catch (Exception e) {
            e.printStackTrace();
            JsonUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, e.getMessage());
        }
    }
}
