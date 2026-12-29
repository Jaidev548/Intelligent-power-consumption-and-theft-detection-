package com.power.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.power.dao.ActivityLogDAO;
import com.power.dao.CustomerDAO;
import com.power.dao.MeterDAO;
import com.power.dao.NotificationDAO;
import com.power.dao.UserDAO;
import com.power.model.Customer;
import com.power.model.Meter;
import com.power.model.Notification;
import com.power.model.User;
import com.power.util.DBConnection;
import com.power.util.JsonUtil;
import com.power.util.ValidationUtil;
import org.mindrot.jbcrypt.BCrypt;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.*;
import java.io.IOException;
import java.sql.Date;
import java.sql.Timestamp;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;

@WebServlet("/api/auth/*")
public class AuthServlet extends HttpServlet {

    private final UserDAO userDAO = new UserDAO();
    private final CustomerDAO customerDAO = new CustomerDAO();
    private final MeterDAO meterDAO = new MeterDAO();
    private final NotificationDAO notificationDAO = new NotificationDAO();
    private final ActivityLogDAO logDAO = new ActivityLogDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String path = req.getPathInfo() == null ? "" : req.getPathInfo();
        if ("/session".equals(path)) {
            HttpSession session = req.getSession(false);
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("databaseMode", DBConnection.getActiveDatabaseMode());
            if (session == null || session.getAttribute("userId") == null) {
                data.put("authenticated", false);
                JsonUtil.sendSuccess(resp, "Session checked", data);
                return;
            }
            data.put("authenticated", true);
            data.put("userId", session.getAttribute("userId"));
            data.put("username", session.getAttribute("username"));
            data.put("fullName", session.getAttribute("fullName"));
            data.put("email", session.getAttribute("email"));
            data.put("role", session.getAttribute("role"));
            data.put("customerId", session.getAttribute("customerId"));
            JsonUtil.sendSuccess(resp, "Active session", data);
            return;
        }
        JsonUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Unknown auth endpoint.");
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String path = req.getPathInfo() == null ? "" : req.getPathInfo();
        try {
            switch (path) {
                case "/login":
                    handleLogin(req, resp);
                    break;
                case "/register":
                    handleRegister(req, resp);
                    break;
                case "/logout":
                    handleLogout(req, resp);
                    break;
                case "/forgot-password":
                    handleForgotPassword(req, resp);
                    break;
                case "/reset-password":
                    handleResetPassword(req, resp);
                    break;
                default:
                    JsonUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Unknown auth endpoint.");
            }
        } catch (Exception e) {
            e.printStackTrace();
            JsonUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Server error: " + e.getMessage());
        }
    }

    private void handleLogin(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        JsonNode body = JsonUtil.readBody(req);
        String identifier = ValidationUtil.cleanRaw(body.path("identifier").asText(""));
        if (identifier.isEmpty()) {
            identifier = ValidationUtil.cleanRaw(body.path("email").asText(""));
        }
        String password = body.path("password").asText("");
        String expectedRole = ValidationUtil.cleanRaw(body.path("role").asText(""));

        if (ValidationUtil.isBlank(identifier) || ValidationUtil.isBlank(password)) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Email/username and password are required.");
            return;
        }

        User user = userDAO.findByEmailOrUsername(identifier);
        if (user == null || !BCrypt.checkpw(password, user.getPasswordHash())) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_UNAUTHORIZED, "Invalid credentials.");
            return;
        }
        if (!"ACTIVE".equalsIgnoreCase(user.getStatus())) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN, "Account is inactive. Contact Grid Admin.");
            return;
        }
        if (!expectedRole.isEmpty() && !expectedRole.equalsIgnoreCase(user.getRole())) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN,
                    "Please use the " + user.getRole().toLowerCase() + " login tab for this account.");
            return;
        }

        Customer customer = "CUSTOMER".equalsIgnoreCase(user.getRole())
                ? customerDAO.findByUserId(user.getId())
                : null;

        HttpSession old = req.getSession(false);
        if (old != null) old.invalidate();
        HttpSession session = req.getSession(true);
        session.setAttribute("userId", user.getId());
        session.setAttribute("username", user.getUsername());
        session.setAttribute("fullName", user.getFullName());
        session.setAttribute("email", user.getEmail());
        session.setAttribute("role", user.getRole());
        if (customer != null) {
            session.setAttribute("customerId", customer.getId());
        }

        if ("ADMIN".equalsIgnoreCase(user.getRole())) {
            logDAO.log(user.getId(), user.getFullName(), "ADMIN_LOGIN", "Auth", "Administrator signed in.");
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("userId", user.getId());
        data.put("username", user.getUsername());
        data.put("fullName", user.getFullName());
        data.put("email", user.getEmail());
        data.put("role", user.getRole());
        data.put("customerId", customer != null ? customer.getId() : null);
        data.put("redirect", "ADMIN".equalsIgnoreCase(user.getRole()) ? "admin/dashboard.html" : "customer/dashboard.html");
        data.put("databaseMode", DBConnection.getActiveDatabaseMode());
        JsonUtil.sendSuccess(resp, "Login successful", data);
    }

    private void handleRegister(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        JsonNode body = JsonUtil.readBody(req);
        String fullName = ValidationUtil.sanitize(body.path("fullName").asText(""));
        String username = ValidationUtil.cleanRaw(body.path("username").asText(""));
        String email = ValidationUtil.cleanRaw(body.path("email").asText(""));
        String password = body.path("password").asText("");
        String phone = ValidationUtil.sanitize(body.path("phone").asText(""));
        String address = ValidationUtil.sanitize(body.path("address").asText(""));
        String city = ValidationUtil.sanitize(body.path("city").asText("Bengaluru"));
        String pincode = ValidationUtil.sanitize(body.path("pincode").asText("560001"));
        String connectionType = ValidationUtil.cleanRaw(body.path("connectionType").asText("RESIDENTIAL")).toUpperCase();

        if (ValidationUtil.isBlank(fullName) || ValidationUtil.isBlank(email) || ValidationUtil.isBlank(password) || ValidationUtil.isBlank(address)) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Full name, email, password, and address are required.");
            return;
        }
        if (!ValidationUtil.isValidEmail(email)) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Please enter a valid email address.");
            return;
        }
        if (password.length() < 6) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Password must be at least 6 characters.");
            return;
        }
        if (username.isEmpty()) {
            username = email.split("@")[0].replaceAll("[^a-zA-Z0-9._-]", "") + (100 + new Random().nextInt(900));
        }
        if (userDAO.findByEmailOrUsername(email) != null || userDAO.findByEmailOrUsername(username) != null) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_CONFLICT, "An account with this email or username already exists.");
            return;
        }
        if (!"RESIDENTIAL".equals(connectionType) && !"COMMERCIAL".equals(connectionType) && !"INDUSTRIAL".equals(connectionType)) {
            connectionType = "RESIDENTIAL";
        }

        User user = new User();
        user.setUsername(username);
        user.setEmail(email);
        user.setPasswordHash(BCrypt.hashpw(password, BCrypt.gensalt(10)));
        user.setFullName(fullName);
        user.setRole("CUSTOMER");
        user.setStatus("ACTIVE");
        int userId = userDAO.createUser(user);

        Customer customer = new Customer();
        customer.setUserId(userId);
        customer.setCustomerCode(customerDAO.generateNextCode());
        customer.setFullName(fullName);
        customer.setEmail(email);
        customer.setPhone(phone);
        customer.setAddress(address);
        customer.setCity(city.isEmpty() ? "Bengaluru" : city);
        customer.setPincode(pincode.isEmpty() ? "560001" : pincode);
        customer.setConnectionType(connectionType);
        customer.setStatus("ACTIVE");
        int customerId = customerDAO.createCustomer(customer);

        // Provision a simulated smart meter automatically for the newly registered customer
        Meter meter = new Meter();
        meter.setMeterCode(meterDAO.generateNextCode());
        meter.setCustomerId(customerId);
        meter.setMeterType(connectionType);
        meter.setLocation(city + " Smart Feeder");
        meter.setNominalVoltage("INDUSTRIAL".equals(connectionType) ? 415.0 : 230.0);
        meter.setMaxLoadKw("INDUSTRIAL".equals(connectionType) ? 60.0 : ("COMMERCIAL".equals(connectionType) ? 25.0 : 8.0));
        meter.setCurrentReadingKwh(100.0);
        meter.setLastVoltage(meter.getNominalVoltage());
        meter.setLastCurrent(2.5);
        meter.setStatus("ACTIVE");
        meter.setInstalledAt(new Date(System.currentTimeMillis()));
        meterDAO.createMeter(meter);

        Notification notif = new Notification();
        notif.setUserId(userId);
        notif.setTargetRole("CUSTOMER");
        notif.setCategory("SYSTEM");
        notif.setTitle("Welcome to Intelligent Power Grid");
        notif.setMessage("Your account " + customer.getCustomerCode() + " and simulated smart meter " + meter.getMeterCode() + " are active.");
        notif.setSeverity("INFO");
        notif.setRead(false);
        notificationDAO.insert(notif);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("customerCode", customer.getCustomerCode());
        data.put("meterCode", meter.getMeterCode());
        JsonUtil.sendSuccess(resp, "Registration successful! You may now sign in.", data);
    }

    private void handleLogout(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        HttpSession session = req.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        JsonUtil.sendSuccess(resp, "Logged out safely.", null);
    }

    private void handleForgotPassword(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        JsonNode body = JsonUtil.readBody(req);
        String email = ValidationUtil.cleanRaw(body.path("email").asText(""));
        if (!ValidationUtil.isValidEmail(email)) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Valid registered email is required.");
            return;
        }
        User user = userDAO.findByEmailOrUsername(email);
        if (user == null) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "No account found for that email.");
            return;
        }
        String token = String.valueOf(100000 + new Random().nextInt(899999));
        Timestamp expiry = new Timestamp(System.currentTimeMillis() + 15 * 60 * 1000L);
        userDAO.setResetToken(user.getId(), token, expiry);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("email", user.getEmail());
        data.put("demoResetCode", token);
        data.put("note", "Simulated reset verification code generated for academic demo (valid 15 min).");
        JsonUtil.sendSuccess(resp, "Verification code generated.", data);
    }

    private void handleResetPassword(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        JsonNode body = JsonUtil.readBody(req);
        String email = ValidationUtil.cleanRaw(body.path("email").asText(""));
        String token = ValidationUtil.cleanRaw(body.path("token").asText(""));
        String newPassword = body.path("newPassword").asText("");

        if (ValidationUtil.isBlank(email) || ValidationUtil.isBlank(token) || newPassword.length() < 6) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Email, verification code, and new password (min 6 chars) are required.");
            return;
        }
        User user = userDAO.findByResetToken(email, token);
        if (user == null || user.getResetTokenExpiry() == null
                || user.getResetTokenExpiry().getTime() < System.currentTimeMillis()) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid or expired verification code.");
            return;
        }
        userDAO.updatePassword(user.getId(), BCrypt.hashpw(newPassword, BCrypt.gensalt(10)));
        JsonUtil.sendSuccess(resp, "Password updated successfully. You can now sign in.", null);
    }
}
