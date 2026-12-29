package com.power.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.power.dao.*;
import com.power.model.Customer;
import com.power.model.Meter;
import com.power.model.User;
import com.power.util.JsonUtil;
import com.power.util.ValidationUtil;
import org.mindrot.jbcrypt.BCrypt;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.*;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

@WebServlet("/api/admin/customers")
public class CustomerManagementServlet extends HttpServlet {

    private final CustomerDAO customerDAO = new CustomerDAO();
    private final UserDAO userDAO = new UserDAO();
    private final MeterDAO meterDAO = new MeterDAO();
    private final ConsumptionDAO consumptionDAO = new ConsumptionDAO();
    private final BillDAO billDAO = new BillDAO();
    private final ActivityLogDAO logDAO = new ActivityLogDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        try {
            String idParam = req.getParameter("id");
            if (idParam != null && !idParam.trim().isEmpty()) {
                int id = ValidationUtil.parseInt(idParam, -1);
                Customer c = customerDAO.findById(id);
                if (c == null) {
                    JsonUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Customer not found.");
                    return;
                }
                Map<String, Object> details = new LinkedHashMap<>();
                details.put("customer", c);
                details.put("meter", meterDAO.findByCustomerId(id));
                details.put("consumptionHistory", consumptionDAO.getCustomerDailyRecords(id, 30));
                details.put("billingHistory", billDAO.findByCustomerId(id));
                JsonUtil.sendSuccess(resp, "Customer details loaded", details);
                return;
            }
            String search = req.getParameter("search");
            JsonUtil.sendSuccess(resp, "Customers loaded", customerDAO.findAll(search));
        } catch (Exception e) {
            e.printStackTrace();
            JsonUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, e.getMessage());
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        try {
            JsonNode body = JsonUtil.readBody(req);
            String fullName = ValidationUtil.sanitize(body.path("fullName").asText(""));
            String email = ValidationUtil.cleanRaw(body.path("email").asText(""));
            String phone = ValidationUtil.sanitize(body.path("phone").asText(""));
            String address = ValidationUtil.sanitize(body.path("address").asText(""));
            String city = ValidationUtil.sanitize(body.path("city").asText("Bengaluru"));
            String pincode = ValidationUtil.sanitize(body.path("pincode").asText("560001"));
            String customerCode = ValidationUtil.cleanRaw(body.path("customerCode").asText(""));
            String connectionType = ValidationUtil.cleanRaw(body.path("connectionType").asText("RESIDENTIAL")).toUpperCase();
            String password = body.path("password").asText("customer123");
            int meterId = body.path("meterId").asInt(0);

            if (ValidationUtil.isBlank(fullName) || !ValidationUtil.isValidEmail(email) || ValidationUtil.isBlank(address)) {
                JsonUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Full name, valid email, and address are required.");
                return;
            }
            if (userDAO.findByEmailOrUsername(email) != null) {
                JsonUtil.sendError(resp, HttpServletResponse.SC_CONFLICT, "Email is already registered.");
                return;
            }
            if (customerCode.isEmpty()) {
                customerCode = customerDAO.generateNextCode();
            }

            User user = new User();
            user.setUsername(email.split("@")[0] + "_" + (System.currentTimeMillis() % 1000));
            user.setEmail(email);
            user.setPasswordHash(BCrypt.hashpw(password.isEmpty() ? "customer123" : password, BCrypt.gensalt(10)));
            user.setFullName(fullName);
            user.setRole("CUSTOMER");
            user.setStatus("ACTIVE");
            int userId = userDAO.createUser(user);

            Customer c = new Customer();
            c.setUserId(userId);
            c.setCustomerCode(customerCode);
            c.setFullName(fullName);
            c.setEmail(email);
            c.setPhone(phone);
            c.setAddress(address);
            c.setCity(city);
            c.setPincode(pincode);
            c.setConnectionType(connectionType);
            c.setStatus("ACTIVE");
            int customerId = customerDAO.createCustomer(c);

            if (meterId > 0) {
                meterDAO.assignMeter(meterId, customerId);
            }

            HttpSession session = req.getSession(false);
            logDAO.log((Integer) session.getAttribute("userId"), (String) session.getAttribute("fullName"),
                    "CUSTOMER_ADD", customerCode, "Added customer " + fullName + " (" + connectionType + ")");

            JsonUtil.sendSuccess(resp, "Customer added successfully.", customerDAO.findById(customerId));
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
            Customer existing = customerDAO.findById(id);
            if (existing == null) {
                JsonUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Customer not found.");
                return;
            }

            existing.setCustomerCode(ValidationUtil.cleanRaw(body.path("customerCode").asText(existing.getCustomerCode())));
            existing.setFullName(ValidationUtil.sanitize(body.path("fullName").asText(existing.getFullName())));
            existing.setEmail(ValidationUtil.cleanRaw(body.path("email").asText(existing.getEmail())));
            existing.setPhone(ValidationUtil.sanitize(body.path("phone").asText(existing.getPhone() == null ? "" : existing.getPhone())));
            existing.setAddress(ValidationUtil.sanitize(body.path("address").asText(existing.getAddress())));
            existing.setCity(ValidationUtil.sanitize(body.path("city").asText(existing.getCity())));
            existing.setPincode(ValidationUtil.sanitize(body.path("pincode").asText(existing.getPincode())));
            existing.setConnectionType(ValidationUtil.cleanRaw(body.path("connectionType").asText(existing.getConnectionType())).toUpperCase());
            existing.setStatus(ValidationUtil.cleanRaw(body.path("status").asText(existing.getStatus())).toUpperCase());
            customerDAO.updateCustomer(existing);

            if (existing.getUserId() != null) {
                userDAO.updateFullName(existing.getUserId(), existing.getFullName());
            }

            if (body.has("meterId")) {
                int meterId = body.path("meterId").asInt(0);
                if (meterId > 0) {
                    Meter oldMeter = meterDAO.findByCustomerId(id);
                    if (oldMeter != null && oldMeter.getId() != meterId) {
                        meterDAO.assignMeter(oldMeter.getId(), null);
                    }
                    meterDAO.assignMeter(meterId, id);
                }
            }

            HttpSession session = req.getSession(false);
            logDAO.log((Integer) session.getAttribute("userId"), (String) session.getAttribute("fullName"),
                    "CUSTOMER_UPDATE", existing.getCustomerCode(), "Updated customer details & status=" + existing.getStatus());

            JsonUtil.sendSuccess(resp, "Customer updated successfully.", customerDAO.findById(id));
        } catch (Exception e) {
            e.printStackTrace();
            JsonUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, e.getMessage());
        }
    }

    @Override
    protected void doDelete(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        try {
            int id = ValidationUtil.parseInt(req.getParameter("id"), 0);
            String mode = ValidationUtil.cleanRaw(req.getParameter("mode"));
            Customer existing = customerDAO.findById(id);
            if (existing == null) {
                JsonUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Customer not found.");
                return;
            }
            HttpSession session = req.getSession(false);
            if ("deactivate".equalsIgnoreCase(mode)) {
                customerDAO.updateStatus(id, "INACTIVE");
                logDAO.log((Integer) session.getAttribute("userId"), (String) session.getAttribute("fullName"),
                        "CUSTOMER_DEACTIVATE", existing.getCustomerCode(), "Deactivated customer " + existing.getFullName());
                JsonUtil.sendSuccess(resp, "Customer deactivated.", null);
            } else {
                customerDAO.deleteCustomer(id);
                logDAO.log((Integer) session.getAttribute("userId"), (String) session.getAttribute("fullName"),
                        "CUSTOMER_DELETE", existing.getCustomerCode(), "Deleted customer " + existing.getFullName());
                JsonUtil.sendSuccess(resp, "Customer deleted.", null);
            }
        } catch (Exception e) {
            e.printStackTrace();
            JsonUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, e.getMessage());
        }
    }
}
