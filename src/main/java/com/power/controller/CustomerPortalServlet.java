package com.power.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.power.dao.*;
import com.power.model.Customer;
import com.power.model.Meter;
import com.power.model.Payment;
import com.power.model.User;
import com.power.service.BillingService;
import com.power.util.JsonUtil;
import com.power.util.ValidationUtil;
import org.mindrot.jbcrypt.BCrypt;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.*;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

@WebServlet("/api/customer/*")
public class CustomerPortalServlet extends HttpServlet {

    private final CustomerDAO customerDAO = new CustomerDAO();
    private final UserDAO userDAO = new UserDAO();
    private final MeterDAO meterDAO = new MeterDAO();
    private final MeterReadingDAO readingDAO = new MeterReadingDAO();
    private final ConsumptionDAO consumptionDAO = new ConsumptionDAO();
    private final BillDAO billDAO = new BillDAO();
    private final TheftAlertDAO alertDAO = new TheftAlertDAO();
    private final TariffDAO tariffDAO = new TariffDAO();
    private final BillingService billingService = new BillingService();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String path = req.getPathInfo() == null ? "" : req.getPathInfo();
        if (!"/dashboard".equals(path)) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Unknown customer endpoint.");
            return;
        }
        try {
            HttpSession session = req.getSession(false);
            int userId = (Integer) session.getAttribute("userId");
            Customer customer = customerDAO.findByUserId(userId);
            if (customer == null) {
                JsonUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Customer profile not found.");
                return;
            }
            Meter meter = meterDAO.findByCustomerId(customer.getId());
            Map<String, Object> insights = billingService.estimateCustomerInsights(customer, meter);

            Map<String, Object> data = new LinkedHashMap<>();
            data.put("customer", customer);
            data.put("meter", meter);
            data.put("insights", insights);
            data.put("monthlyChart", consumptionDAO.getMonthlySeries(customer.getId(), 6));
            data.put("dailyChart", consumptionDAO.getDailySeries(customer.getId(), 7));
            data.put("dailyHistory", consumptionDAO.getCustomerDailyRecords(customer.getId(), 30));
            data.put("recentReadings", readingDAO.findByCustomerId(customer.getId(), 15));
            data.put("bills", billDAO.findByCustomerId(customer.getId()));
            data.put("alerts", alertDAO.findByCustomerId(customer.getId()));
            data.put("tariff", tariffDAO.findByConnectionType(customer.getConnectionType()));
            JsonUtil.sendSuccess(resp, "Customer dashboard loaded", data);
        } catch (Exception e) {
            e.printStackTrace();
            JsonUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, e.getMessage());
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String path = req.getPathInfo() == null ? "" : req.getPathInfo();
        if (!"/pay".equals(path)) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Unknown customer endpoint.");
            return;
        }
        try {
            HttpSession session = req.getSession(false);
            int userId = (Integer) session.getAttribute("userId");
            Customer customer = customerDAO.findByUserId(userId);
            if (customer == null) {
                JsonUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN, "Customer profile missing.");
                return;
            }
            JsonNode body = JsonUtil.readBody(req);
            int billId = body.path("billId").asInt(0);
            String method = body.path("paymentMethod").asText("UPI");

            Payment payment = billingService.payBill(billId, customer.getId(), method);
            JsonUtil.sendSuccess(resp, "Bill paid successfully! Receipt " + payment.getReceiptNumber(), payment);
        } catch (SecurityException se) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN, se.getMessage());
        } catch (IllegalArgumentException | IllegalStateException ie) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, ie.getMessage());
        } catch (Exception e) {
            e.printStackTrace();
            JsonUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, e.getMessage());
        }
    }

    @Override
    protected void doPut(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String path = req.getPathInfo() == null ? "" : req.getPathInfo();
        if (!"/profile".equals(path)) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Unknown customer endpoint.");
            return;
        }
        try {
            HttpSession session = req.getSession(false);
            int userId = (Integer) session.getAttribute("userId");
            Customer customer = customerDAO.findByUserId(userId);
            if (customer == null) {
                JsonUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Customer profile not found.");
                return;
            }

            JsonNode body = JsonUtil.readBody(req);
            String fullName = ValidationUtil.sanitize(body.path("fullName").asText(customer.getFullName()));
            String phone = ValidationUtil.sanitize(body.path("phone").asText(customer.getPhone() == null ? "" : customer.getPhone()));
            String address = ValidationUtil.sanitize(body.path("address").asText(customer.getAddress()));
            String city = ValidationUtil.sanitize(body.path("city").asText(customer.getCity()));
            String pincode = ValidationUtil.sanitize(body.path("pincode").asText(customer.getPincode()));
            String newPassword = body.path("newPassword").asText("");
            String currentPassword = body.path("currentPassword").asText("");

            if (ValidationUtil.isBlank(fullName) || ValidationUtil.isBlank(address)) {
                JsonUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Full name and address cannot be empty.");
                return;
            }

            customer.setFullName(fullName);
            customer.setPhone(phone);
            customer.setAddress(address);
            customer.setCity(city);
            customer.setPincode(pincode);
            customerDAO.updateCustomer(customer);
            userDAO.updateFullName(userId, fullName);
            session.setAttribute("fullName", fullName);

            if (!newPassword.isEmpty()) {
                User u = userDAO.findById(userId);
                if (!BCrypt.checkpw(currentPassword, u.getPasswordHash())) {
                    JsonUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Current password is incorrect.");
                    return;
                }
                if (newPassword.length() < 6) {
                    JsonUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "New password must be at least 6 characters.");
                    return;
                }
                userDAO.updatePassword(userId, BCrypt.hashpw(newPassword, BCrypt.gensalt(10)));
            }

            JsonUtil.sendSuccess(resp, "Profile updated successfully.", customerDAO.findById(customer.getId()));
        } catch (Exception e) {
            e.printStackTrace();
            JsonUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, e.getMessage());
        }
    }
}
