package com.power.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.power.dao.ActivityLogDAO;
import com.power.dao.MeterReadingDAO;
import com.power.service.MeterSimulationService;
import com.power.util.JsonUtil;
import com.power.util.ValidationUtil;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.*;
import java.io.IOException;
import java.util.Map;

@WebServlet("/api/admin/simulation/*")
public class SimulationServlet extends HttpServlet {

    private final MeterSimulationService simulationService = new MeterSimulationService();
    private final MeterReadingDAO readingDAO = new MeterReadingDAO();
    private final ActivityLogDAO logDAO = new ActivityLogDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        try {
            int meterId = ValidationUtil.parseInt(req.getParameter("meterId"), 0);
            int limit = ValidationUtil.parseInt(req.getParameter("limit"), 40);
            JsonUtil.sendSuccess(resp, "Simulated readings loaded",
                    readingDAO.findRecent(meterId > 0 ? meterId : null, limit));
        } catch (Exception e) {
            e.printStackTrace();
            JsonUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, e.getMessage());
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String path = req.getPathInfo() == null ? "" : req.getPathInfo();
        try {
            if ("/tick".equals(path)) {
                Map<String, Object> summary = simulationService.simulateAllActiveMeters();
                JsonUtil.sendSuccess(resp, "Simulated telemetry tick completed.", summary);
                return;
            }
            if ("/manual".equals(path)) {
                JsonNode body = JsonUtil.readBody(req);
                int meterId = body.path("meterId").asInt(0);
                if (meterId <= 0) {
                    JsonUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Please select a smart meter.");
                    return;
                }
                String scenario = body.path("scenario").asText("MANUAL");
                Double units = body.has("unitsConsumed") && !body.path("unitsConsumed").isNull()
                        ? body.path("unitsConsumed").asDouble() : null;
                Double supplied = body.has("suppliedEnergyKwh") && !body.path("suppliedEnergyKwh").isNull()
                        ? body.path("suppliedEnergyKwh").asDouble() : null;
                Double voltage = body.has("voltage") && !body.path("voltage").isNull()
                        ? body.path("voltage").asDouble() : null;
                Double current = body.has("currentAmp") && !body.path("currentAmp").isNull()
                        ? body.path("currentAmp").asDouble() : null;
                boolean tamper = body.path("tamperFlag").asBoolean(false);

                Map<String, Object> res = simulationService.simulateMeter(
                        meterId, scenario, units, supplied, voltage, current, tamper);

                HttpSession session = req.getSession(false);
                logDAO.log((Integer) session.getAttribute("userId"), (String) session.getAttribute("fullName"),
                        "SIMULATION_RUN", "Meter#" + meterId, "Injected simulated reading (" + scenario + ")");

                JsonUtil.sendSuccess(resp, "Simulated meter reading recorded and evaluated.", res);
                return;
            }
            JsonUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Unknown simulation endpoint.");
        } catch (Exception e) {
            e.printStackTrace();
            JsonUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, e.getMessage());
        }
    }
}
