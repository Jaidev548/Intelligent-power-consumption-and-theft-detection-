package com.power.dao;

import com.power.model.Customer;
import com.power.util.DBConnection;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class CustomerDAO {

    public List<Customer> findAll(String search) throws SQLException {
        StringBuilder sql = new StringBuilder(
                "SELECT c.*, " +
                "(SELECT m.meter_code FROM meters m WHERE m.customer_id = c.id ORDER BY m.id ASC LIMIT 1) AS assigned_meter_code, " +
                "COALESCE((SELECT SUM(cr.units_kwh) FROM consumption_records cr WHERE cr.customer_id = c.id), 0) AS total_kwh " +
                "FROM customers c ");
        boolean hasSearch = search != null && !search.trim().isEmpty();
        if (hasSearch) {
            sql.append("WHERE LOWER(c.full_name) LIKE ? OR LOWER(c.customer_code) LIKE ? OR LOWER(c.email) LIKE ? OR LOWER(c.address) LIKE ? ");
        }
        sql.append("ORDER BY c.id DESC");

        List<Customer> list = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            if (hasSearch) {
                String pattern = "%" + search.trim().toLowerCase() + "%";
                ps.setString(1, pattern);
                ps.setString(2, pattern);
                ps.setString(3, pattern);
                ps.setString(4, pattern);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(mapRow(rs));
            }
        }
        return list;
    }

    public Customer findById(int id) throws SQLException {
        String sql = "SELECT c.*, " +
                "(SELECT m.meter_code FROM meters m WHERE m.customer_id = c.id ORDER BY m.id ASC LIMIT 1) AS assigned_meter_code, " +
                "COALESCE((SELECT SUM(cr.units_kwh) FROM consumption_records cr WHERE cr.customer_id = c.id), 0) AS total_kwh " +
                "FROM customers c WHERE c.id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return mapRow(rs);
            }
        }
        return null;
    }

    public Customer findByUserId(int userId) throws SQLException {
        String sql = "SELECT c.*, " +
                "(SELECT m.meter_code FROM meters m WHERE m.customer_id = c.id ORDER BY m.id ASC LIMIT 1) AS assigned_meter_code, " +
                "COALESCE((SELECT SUM(cr.units_kwh) FROM consumption_records cr WHERE cr.customer_id = c.id), 0) AS total_kwh " +
                "FROM customers c WHERE c.user_id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return mapRow(rs);
            }
        }
        return null;
    }

    public int createCustomer(Customer c) throws SQLException {
        String sql = "INSERT INTO customers (user_id, customer_code, full_name, email, phone, address, city, pincode, connection_type, status) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            if (c.getUserId() != null) ps.setInt(1, c.getUserId());
            else ps.setNull(1, Types.INTEGER);
            ps.setString(2, c.getCustomerCode());
            ps.setString(3, c.getFullName());
            ps.setString(4, c.getEmail());
            ps.setString(5, c.getPhone());
            ps.setString(6, c.getAddress());
            ps.setString(7, c.getCity() != null ? c.getCity() : "Bengaluru");
            ps.setString(8, c.getPincode() != null ? c.getPincode() : "560001");
            ps.setString(9, c.getConnectionType() != null ? c.getConnectionType() : "RESIDENTIAL");
            ps.setString(10, c.getStatus() != null ? c.getStatus() : "ACTIVE");
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) return keys.getInt(1);
            }
        }
        return -1;
    }

    public void updateCustomer(Customer c) throws SQLException {
        String sql = "UPDATE customers SET customer_code = ?, full_name = ?, email = ?, phone = ?, address = ?, city = ?, pincode = ?, connection_type = ?, status = ?, updated_at = ? WHERE id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, c.getCustomerCode());
            ps.setString(2, c.getFullName());
            ps.setString(3, c.getEmail());
            ps.setString(4, c.getPhone());
            ps.setString(5, c.getAddress());
            ps.setString(6, c.getCity());
            ps.setString(7, c.getPincode());
            ps.setString(8, c.getConnectionType());
            ps.setString(9, c.getStatus());
            ps.setTimestamp(10, new Timestamp(System.currentTimeMillis()));
            ps.setInt(11, c.getId());
            ps.executeUpdate();
        }
    }

    public void updateStatus(int id, String status) throws SQLException {
        String sql = "UPDATE customers SET status = ?, updated_at = ? WHERE id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, status);
            ps.setTimestamp(2, new Timestamp(System.currentTimeMillis()));
            ps.setInt(3, id);
            ps.executeUpdate();
        }
    }

    public void deleteCustomer(int id) throws SQLException {
        String sql = "DELETE FROM customers WHERE id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            ps.executeUpdate();
        }
    }

    public String generateNextCode() throws SQLException {
        String sql = "SELECT COALESCE(MAX(id), 0) + 1001 FROM customers";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                return "CUST-" + rs.getInt(1);
            }
        }
        return "CUST-" + System.currentTimeMillis() % 10000;
    }

    public int countAll() throws SQLException {
        String sql = "SELECT COUNT(*) FROM customers";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    private Customer mapRow(ResultSet rs) throws SQLException {
        Customer c = new Customer();
        c.setId(rs.getInt("id"));
        int uid = rs.getInt("user_id");
        c.setUserId(rs.wasNull() ? null : uid);
        c.setCustomerCode(rs.getString("customer_code"));
        c.setFullName(rs.getString("full_name"));
        c.setEmail(rs.getString("email"));
        c.setPhone(rs.getString("phone"));
        c.setAddress(rs.getString("address"));
        c.setCity(rs.getString("city"));
        c.setPincode(rs.getString("pincode"));
        c.setConnectionType(rs.getString("connection_type"));
        c.setStatus(rs.getString("status"));
        c.setAssignedMeterCode(rs.getString("assigned_meter_code"));
        c.setTotalConsumptionKwh(rs.getDouble("total_kwh"));
        c.setCreatedAt(rs.getTimestamp("created_at"));
        c.setUpdatedAt(rs.getTimestamp("updated_at"));
        return c;
    }
}
