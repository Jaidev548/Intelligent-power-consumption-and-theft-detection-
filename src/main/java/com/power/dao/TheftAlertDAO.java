package com.power.dao;

import com.power.model.TheftAlert;
import com.power.util.DBConnection;

import java.sql.*;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class TheftAlertDAO {

    public int insertAlert(TheftAlert a) throws SQLException {
        String sql = "INSERT INTO theft_alerts (meter_id, customer_id, reading_id, detection_type, previous_reading, " +
                "current_reading, difference_kwh, variance_percent, severity, investigation_status, description, admin_remarks) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, a.getMeterId());
            if (a.getCustomerId() != null) ps.setInt(2, a.getCustomerId());
            else ps.setNull(2, Types.INTEGER);
            if (a.getReadingId() != null) ps.setInt(3, a.getReadingId());
            else ps.setNull(3, Types.INTEGER);
            ps.setString(4, a.getDetectionType());
            ps.setDouble(5, a.getPreviousReading());
            ps.setDouble(6, a.getCurrentReading());
            ps.setDouble(7, a.getDifferenceKwh());
            ps.setDouble(8, a.getVariancePercent());
            ps.setString(9, a.getSeverity());
            ps.setString(10, a.getInvestigationStatus());
            ps.setString(11, a.getDescription());
            ps.setString(12, a.getAdminRemarks());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) return keys.getInt(1);
            }
        }
        return -1;
    }

    public List<TheftAlert> findAll(String statusFilter) throws SQLException {
        StringBuilder sql = new StringBuilder(
                "SELECT ta.*, m.meter_code, COALESCE(c.full_name, 'Unassigned') AS customer_name " +
                "FROM theft_alerts ta " +
                "JOIN meters m ON ta.meter_id = m.id " +
                "LEFT JOIN customers c ON ta.customer_id = c.id ");
        boolean hasFilter = statusFilter != null && !statusFilter.trim().isEmpty() && !"ALL".equalsIgnoreCase(statusFilter);
        if (hasFilter) {
            sql.append("WHERE LOWER(ta.investigation_status) = LOWER(?) ");
        }
        sql.append("ORDER BY ta.detected_at DESC, ta.id DESC");

        List<TheftAlert> list = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            if (hasFilter) ps.setString(1, statusFilter.trim());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(mapRow(rs));
            }
        }
        return list;
    }

    public List<TheftAlert> findByCustomerId(int customerId) throws SQLException {
        String sql = "SELECT ta.*, m.meter_code, COALESCE(c.full_name, 'Unassigned') AS customer_name " +
                "FROM theft_alerts ta " +
                "JOIN meters m ON ta.meter_id = m.id " +
                "LEFT JOIN customers c ON ta.customer_id = c.id " +
                "WHERE ta.customer_id = ? ORDER BY ta.detected_at DESC, ta.id DESC";
        List<TheftAlert> list = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, customerId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(mapRow(rs));
            }
        }
        return list;
    }

    public TheftAlert findById(int id) throws SQLException {
        String sql = "SELECT ta.*, m.meter_code, COALESCE(c.full_name, 'Unassigned') AS customer_name " +
                "FROM theft_alerts ta " +
                "JOIN meters m ON ta.meter_id = m.id " +
                "LEFT JOIN customers c ON ta.customer_id = c.id " +
                "WHERE ta.id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return mapRow(rs);
            }
        }
        return null;
    }

    public void updateInvestigation(int alertId, String status, String remarks) throws SQLException {
        String sql = "UPDATE theft_alerts SET investigation_status = ?, admin_remarks = ?, updated_at = ? WHERE id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, status);
            ps.setString(2, remarks);
            ps.setTimestamp(3, new Timestamp(System.currentTimeMillis()));
            ps.setInt(4, alertId);
            ps.executeUpdate();
        }
    }

    public int countByStatus(String status) throws SQLException {
        String sql = "SELECT COUNT(*) FROM theft_alerts WHERE LOWER(investigation_status) = LOWER(?)";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, status);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    public List<Map<String, Object>> getBreakdownByStatus() throws SQLException {
        String sql = "SELECT investigation_status, COUNT(*) AS cnt FROM theft_alerts GROUP BY investigation_status";
        List<Map<String, Object>> list = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("status", rs.getString("investigation_status"));
                m.put("count", rs.getInt("cnt"));
                list.add(m);
            }
        }
        return list;
    }

    private TheftAlert mapRow(ResultSet rs) throws SQLException {
        TheftAlert a = new TheftAlert();
        a.setId(rs.getInt("id"));
        a.setMeterId(rs.getInt("meter_id"));
        a.setMeterCode(rs.getString("meter_code"));
        int cid = rs.getInt("customer_id");
        a.setCustomerId(rs.wasNull() ? null : cid);
        a.setCustomerName(rs.getString("customer_name"));
        int rid = rs.getInt("reading_id");
        a.setReadingId(rs.wasNull() ? null : rid);
        a.setDetectionType(rs.getString("detection_type"));
        a.setPreviousReading(rs.getDouble("previous_reading"));
        a.setCurrentReading(rs.getDouble("current_reading"));
        a.setDifferenceKwh(rs.getDouble("difference_kwh"));
        a.setVariancePercent(rs.getDouble("variance_percent"));
        a.setSeverity(rs.getString("severity"));
        a.setInvestigationStatus(rs.getString("investigation_status"));
        a.setDescription(rs.getString("description"));
        a.setAdminRemarks(rs.getString("admin_remarks"));
        a.setDetectedAt(rs.getTimestamp("detected_at"));
        a.setUpdatedAt(rs.getTimestamp("updated_at"));
        return a;
    }
}
