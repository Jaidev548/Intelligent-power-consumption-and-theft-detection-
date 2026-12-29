package com.power.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.power.dao.ActivityLogDAO;
import com.power.dao.BillDAO;
import com.power.dao.TariffDAO;
import com.power.model.ElectricityBill;
import com.power.model.Payment;
import com.power.model.Tariff;
import com.power.service.BillingService;
import com.power.util.JsonUtil;
import com.power.util.ValidationUtil;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.*;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@WebServlet("/api/admin/billing/*")
public class BillingServlet extends HttpServlet {

    private final BillDAO billDAO = new BillDAO();
    private final TariffDAO tariffDAO = new TariffDAO();
    private final BillingService billingService = new BillingService();
    private final ActivityLogDAO logDAO = new ActivityLogDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        try {
            String billIdParam = req.getParameter("billId");
            if (billIdParam != null && !billIdParam.trim().isEmpty()) {
                ElectricityBill bill = billDAO.findById(ValidationUtil.parseInt(billIdParam, 0));
                if (bill == null) {
                    JsonUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Bill not found.");
                    return;
                }
                JsonUtil.sendSuccess(resp, "Bill receipt loaded", bill);
                return;
            }
            String status = req.getParameter("status");
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("bills", billDAO.findAll(status));
            data.put("tariffs", tariffDAO.findAll());
            data.put("summary", billDAO.getSummaryStats());
            JsonUtil.sendSuccess(resp, "Billing data loaded", data);
        } catch (Exception e) {
            e.printStackTrace();
            JsonUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, e.getMessage());
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String path = req.getPathInfo() == null ? "" : req.getPathInfo();
        try {
            JsonNode body = JsonUtil.readBody(req);
            HttpSession session = req.getSession(false);
            if ("/generate".equals(path)) {
                int customerId = body.path("customerId").asInt(0);
                String month = body.path("billingMonth").asText("");
                if (customerId > 0) {
                    ElectricityBill bill = billingService.generateBillForCustomer(customerId, month);
                    logDAO.log((Integer) session.getAttribute("userId"), (String) session.getAttribute("fullName"),
                            "BILL_GENERATE", bill.getBillNumber(), "Generated monthly bill for customer #" + customerId);
                    JsonUtil.sendSuccess(resp, "Bill generated: " + bill.getBillNumber(), bill);
                } else {
                    List<ElectricityBill> list = billingService.generateMonthlyBillsForAll(month);
                    logDAO.log((Integer) session.getAttribute("userId"), (String) session.getAttribute("fullName"),
                            "BILL_BULK_GENERATE", "Month:" + month, "Generated " + list.size() + " monthly bills.");
                    JsonUtil.sendSuccess(resp, "Generated " + list.size() + " monthly bills.", list);
                }
                return;
            }
            if ("/pay".equals(path)) {
                int billId = body.path("billId").asInt(0);
                String method = body.path("paymentMethod").asText("UPI");
                Payment payment = billingService.payBill(billId, null, method);
                logDAO.log((Integer) session.getAttribute("userId"), (String) session.getAttribute("fullName"),
                        "BILL_PAYMENT", payment.getReceiptNumber(), "Marked bill #" + billId + " PAID via " + method);
                JsonUtil.sendSuccess(resp, "Payment recorded. Receipt: " + payment.getReceiptNumber(), payment);
                return;
            }
            JsonUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Unknown billing endpoint.");
        } catch (IllegalStateException | IllegalArgumentException e) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
        } catch (Exception e) {
            e.printStackTrace();
            JsonUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, e.getMessage());
        }
    }

    @Override
    protected void doPut(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String path = req.getPathInfo() == null ? "" : req.getPathInfo();
        if (!"/tariff".equals(path)) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Unknown endpoint.");
            return;
        }
        try {
            JsonNode body = JsonUtil.readBody(req);
            Tariff t = new Tariff();
            t.setId(body.path("id").asInt());
            t.setTariffName(ValidationUtil.sanitize(body.path("tariffName").asText("Demo Tariff")));
            t.setRatePerKwh(Math.max(0.5, body.path("ratePerKwh").asDouble()));
            t.setFixedCharge(Math.max(0.0, body.path("fixedCharge").asDouble()));
            t.setAdditionalCharge(Math.max(0.0, body.path("additionalCharge").asDouble()));
            t.setTaxPercent(Math.max(0.0, body.path("taxPercent").asDouble()));
            t.setTolerancePercent(Math.max(1.0, body.path("tolerancePercent").asDouble(15.0)));
            t.setDropThresholdPercent(Math.max(5.0, body.path("dropThresholdPercent").asDouble(45.0)));
            t.setSpikeMultiplier(Math.max(1.2, body.path("spikeMultiplier").asDouble(2.5)));
            tariffDAO.updateTariff(t);

            HttpSession session = req.getSession(false);
            logDAO.log((Integer) session.getAttribute("userId"), (String) session.getAttribute("fullName"),
                    "TARIFF_UPDATE", t.getTariffName(), "Updated demonstration tariff & detection thresholds.");
            JsonUtil.sendSuccess(resp, "Demonstration tariff and thresholds updated.", tariffDAO.findAll());
        } catch (Exception e) {
            e.printStackTrace();
            JsonUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, e.getMessage());
        }
    }
}
