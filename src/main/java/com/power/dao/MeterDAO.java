package com.power.dao;

import com.power.model.Meter;
import com.power.util.DBConnection;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class MeterDAO {

    public List<Meter> findAll(String statusFilter, String search) throws SQLException {
        StringBuilder sql = new StringBuilder(
                "SELECT m.*, c.full_name AS customer_name, c.customer_code " +
                "FROM meters m LEFT JOIN customers c ON m.customer_id = c.id WHERE 1=1 ");
        List<Object> params = new ArrayList<>();
        if (statusFilter != null && !statusFilter.trim().isEmpty() && !"ALL".equalsIgnoreCase(statusFilter)) {
            sql.append("AND UPPER(m.status) = UPPER(?) ");
            params.add(statusFilter.trim());
        }
        if (search != null && !search.trim().isEmpty()) {
            sql.append("AND (LOWER(m.meter_code) LIKE ? OR LOWER(COALESCE(c.full_name,'')) LIKE ? OR LOWER(COALESCE(m.location,'')) LIKE ?) ");
            String pattern = "%" + search.trim().toLowerCase() + "%";
            params.add(pattern);
            params.add(pattern);
            params.add(pattern);
        }
        sql.append("ORDER BY m.id ASC");

        List<Meter> list = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) {
                ps.setObject(i + 1, params.get(i));
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(mapRow(rs));
            }
        }
        return list;
    }

    public Meter findById(int id) throws SQLException {
        String sql = "SELECT m.*, c.full_name AS customer_name, c.customer_code " +
                "FROM meters m LEFT JOIN customers c ON m.customer_id = c.id WHERE m.id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return mapRow(rs);
            }
        }
        return null;
    }

    public Meter findByCustomerId(int customerId) throws SQLException {
        String sql = "SELECT m.*, c.full_name AS customer_name, c.customer_code " +
                "FROM meters m LEFT JOIN customers c ON m.customer_id = c.id WHERE m.customer_id = ? ORDER BY m.id ASC LIMIT 1";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, customerId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return mapRow(rs);
            }
        }
        return null;
    }

    public int createMeter(Meter m) throws SQLException {
        String sql = "INSERT INTO meters (meter_code, customer_id, meter_type, location, nominal_voltage, max_load_kw, current_reading_kwh, last_voltage, last_current, status, installed_at) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, m.getMeterCode());
            if (m.getCustomerId() != null && m.getCustomerId() > 0) ps.setInt(2, m.getCustomerId());
            else ps.setNull(2, Types.INTEGER);
            ps.setString(3, m.getMeterType());
            ps.setString(4, m.getLocation());
            ps.setDouble(5, m.getNominalVoltage());
            ps.setDouble(6, m.getMaxLoadKw());
            ps.setDouble(7, m.getCurrentReadingKwh());
            ps.setDouble(8, m.getLastVoltage());
            ps.setDouble(9, m.getLastCurrent());
            ps.setString(10, m.getStatus() != null ? m.getStatus() : "ACTIVE");
            ps.setDate(11, m.getInstalledAt() != null ? m.getInstalledAt() : new Date(System.currentTimeMillis()));
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) return keys.getInt(1);
            }
        }
        return -1;
    }

    public void updateMeter(Meter m) throws SQLException {
        String sql = "UPDATE meters SET meter_code = ?, customer_id = ?, meter_type = ?, location = ?, nominal_voltage = ?, max_load_kw = ?, status = ? WHERE id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, m.getMeterCode());
            if (m.getCustomerId() != null && m.getCustomerId() > 0) ps.setInt(2, m.getCustomerId());
            else ps.setNull(2, Types.INTEGER);
            ps.setString(3, m.getMeterType());
            ps.setString(4, m.getLocation());
            ps.setDouble(5, m.getNominalVoltage());
            ps.setDouble(6, m.getMaxLoadKw());
            ps.setString(7, m.getStatus());
            ps.setInt(8, m.getId());
            ps.executeUpdate();
        }
    }

    public void assignMeter(int meterId, Integer customerId) throws SQLException {
        String sql = "UPDATE meters SET customer_id = ?, status = CASE WHEN ? IS NOT NULL AND status = 'INACTIVE' THEN 'ACTIVE' ELSE status END WHERE id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            if (customerId != null && customerId > 0) {
                ps.setInt(1, customerId);
                ps.setInt(2, customerId);
            } else {
                ps.setNull(1, Types.INTEGER);
                ps.setNull(2, Types.INTEGER);
            }
            ps.setInt(3, meterId);
            ps.executeUpdate();
        }
    }

    public void updateStatus(int meterId, String status) throws SQLException {
        String sql = "UPDATE meters SET status = ? WHERE id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, status);
            ps.setInt(2, meterId);
            ps.executeUpdate();
        }
    }

    public void updateReadingSnapshot(int meterId, double currentReading, double voltage, double currentAmp, String newStatus) throws SQLException {
        String sql = "UPDATE meters SET current_reading_kwh = ?, last_voltage = ?, last_current = ?, status = ?, last_reading_at = ? WHERE id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setDouble(1, currentReading);
            ps.setDouble(2, voltage);
            ps.setDouble(3, currentAmp);
            ps.setString(4, newStatus);
            ps.setTimestamp(5, new Timestamp(System.currentTimeMillis()));
            ps.setInt(6, meterId);
            ps.executeUpdate();
        }
    }

    public int countByStatus(String status) throws SQLException {
        String sql = "SELECT COUNT(*) FROM meters WHERE UPPER(status) = UPPER(?)";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, status);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    public String generateNextCode() throws SQLException {
        String sql = "SELECT COALESCE(MAX(id), 0) + 1001 FROM meters";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) return "MTR-" + rs.getInt(1);
        }
        return "MTR-" + (System.currentTimeMillis() % 10000);
    }

    private Meter mapRow(ResultSet rs) throws SQLException {
        Meter m = new Meter();
        m.setId(rs.getInt("id"));
        m.setMeterCode(rs.getString("meter_code"));
        int cid = rs.getInt("customer_id");
        m.setCustomerId(rs.wasNull() ? null : cid);
        m.setCustomerName(rs.getString("customer_name"));
        m.setCustomerCode(rs.getString("customer_code"));
        m.setMeterType(rs.getString("meter_type"));
        m.setLocation(rs.getString("location"));
        m.setNominalVoltage(rs.getDouble("nominal_voltage"));
        m.setMaxLoadKw(rs.getDouble("max_load_kw"));
        m.setCurrentReadingKwh(rs.getDouble("current_reading_kwh"));
        m.setLastVoltage(rs.getDouble("last_voltage"));
        m.setLastCurrent(rs.getDouble("last_current"));
        m.setStatus(rs.getString("status"));
        m.setInstalledAt(rs.getDate("installed_at"));
        m.setLastReadingAt(rs.getTimestamp("last_reading_at"));
        m.setCreatedAt(rs.getTimestamp("created_at"));
        return m;
    }
}
