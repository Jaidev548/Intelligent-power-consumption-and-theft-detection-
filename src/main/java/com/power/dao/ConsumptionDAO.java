package com.power.dao;

import com.power.model.ConsumptionRecord;
import com.power.util.DBConnection;

import java.sql.*;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

public class ConsumptionDAO {

    public void insertRecord(ConsumptionRecord rec) throws SQLException {
        String sql = "INSERT INTO consumption_records (customer_id, meter_id, record_date, billing_month, units_kwh, " +
                "peak_hour, peak_load_kw, efficiency_score, is_simulated) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, rec.getCustomerId());
            ps.setInt(2, rec.getMeterId());
            ps.setDate(3, rec.getRecordDate());
            ps.setString(4, rec.getBillingMonth());
            ps.setDouble(5, rec.getUnitsKwh());
            ps.setInt(6, rec.getPeakHour());
            ps.setDouble(7, rec.getPeakLoadKw());
            ps.setInt(8, rec.getEfficiencyScore());
            ps.setBoolean(9, rec.isSimulated());
            ps.executeUpdate();
        }
    }

    public double getTotalUnitsAllTime() throws SQLException {
        String sql = "SELECT COALESCE(SUM(units_kwh), 0) FROM consumption_records";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getDouble(1) : 0.0;
        }
    }

    public double getTotalUnitsForMonth(String billingMonth) throws SQLException {
        String sql = "SELECT COALESCE(SUM(units_kwh), 0) FROM consumption_records WHERE billing_month = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, billingMonth);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getDouble(1) : 0.0;
            }
        }
    }

    public double getCustomerUnitsForMonth(int customerId, String billingMonth) throws SQLException {
        String sql = "SELECT COALESCE(SUM(units_kwh), 0) FROM consumption_records WHERE customer_id = ? AND billing_month = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, customerId);
            ps.setString(2, billingMonth);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getDouble(1) : 0.0;
            }
        }
    }

    public List<Map<String, Object>> getDailySeries(Integer customerId, int days) throws SQLException {
        LocalDate start = LocalDate.now().minusDays(days - 1);
        StringBuilder sql = new StringBuilder(
                "SELECT record_date, COALESCE(SUM(units_kwh), 0) AS units, AVG(efficiency_score) AS eff " +
                "FROM consumption_records WHERE record_date >= ? ");
        if (customerId != null && customerId > 0) {
            sql.append("AND customer_id = ? ");
        }
        sql.append("GROUP BY record_date ORDER BY record_date ASC");

        Map<LocalDate, Map<String, Object>> byDate = new LinkedHashMap<>();
        for (int i = 0; i < days; i++) {
            LocalDate d = start.plusDays(i);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("label", d.format(DateTimeFormatter.ofPattern("dd MMM")));
            m.put("date", d.toString());
            m.put("units", 0.0);
            m.put("efficiency", 85);
            byDate.put(d, m);
        }

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            ps.setDate(1, java.sql.Date.valueOf(start));
            if (customerId != null && customerId > 0) ps.setInt(2, customerId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    LocalDate d = rs.getDate("record_date").toLocalDate();
                    Map<String, Object> entry = byDate.get(d);
                    if (entry != null) {
                        entry.put("units", Math.round(rs.getDouble("units") * 100.0) / 100.0);
                        entry.put("efficiency", (int) Math.round(rs.getDouble("eff")));
                    }
                }
            }
        }
        return new ArrayList<>(byDate.values());
    }

    public List<Map<String, Object>> getMonthlySeries(Integer customerId, int monthsBack) throws SQLException {
        StringBuilder sql = new StringBuilder(
                "SELECT billing_month, COALESCE(SUM(units_kwh), 0) AS units " +
                "FROM consumption_records WHERE 1=1 ");
        if (customerId != null && customerId > 0) {
            sql.append("AND customer_id = ? ");
        }
        sql.append("GROUP BY billing_month ORDER BY billing_month ASC");

        Map<String, Double> dbTotals = new HashMap<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            if (customerId != null && customerId > 0) ps.setInt(1, customerId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    dbTotals.put(rs.getString("billing_month"), rs.getDouble("units"));
                }
            }
        }

        List<Map<String, Object>> series = new ArrayList<>();
        LocalDate now = LocalDate.now();
        for (int i = monthsBack - 1; i >= 0; i--) {
            LocalDate m = now.minusMonths(i);
            String key = m.format(DateTimeFormatter.ofPattern("yyyy-MM"));
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("month", key);
            item.put("label", m.format(DateTimeFormatter.ofPattern("MMM yyyy")));
            item.put("units", Math.round(dbTotals.getOrDefault(key, 0.0) * 100.0) / 100.0);
            series.add(item);
        }
        return series;
    }

    public List<Map<String, Object>> getCustomerComparison() throws SQLException {
        String sql = "SELECT c.id, c.customer_code, c.full_name, c.connection_type, " +
                "COALESCE(SUM(cr.units_kwh), 0) AS total_units, " +
                "COALESCE(AVG(cr.efficiency_score), 85) AS avg_efficiency " +
                "FROM customers c LEFT JOIN consumption_records cr ON c.id = cr.customer_id " +
                "GROUP BY c.id, c.customer_code, c.full_name, c.connection_type " +
                "ORDER BY total_units DESC";
        List<Map<String, Object>> list = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("customerId", rs.getInt("id"));
                m.put("customerCode", rs.getString("customer_code"));
                m.put("customerName", rs.getString("full_name"));
                m.put("connectionType", rs.getString("connection_type"));
                m.put("totalUnits", Math.round(rs.getDouble("total_units") * 100.0) / 100.0);
                m.put("efficiencyScore", (int) Math.round(rs.getDouble("avg_efficiency")));
                list.add(m);
            }
        }
        return list;
    }

    public List<Map<String, Object>> getCustomerDailyRecords(int customerId, int limit) throws SQLException {
        String sql = "SELECT cr.*, m.meter_code FROM consumption_records cr " +
                "JOIN meters m ON cr.meter_id = m.id " +
                "WHERE cr.customer_id = ? ORDER BY cr.record_date DESC, cr.id DESC LIMIT ?";
        List<Map<String, Object>> list = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, customerId);
            ps.setInt(2, Math.max(1, limit));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", rs.getInt("id"));
                    m.put("meterCode", rs.getString("meter_code"));
                    m.put("recordDate", rs.getDate("record_date").toString());
                    m.put("billingMonth", rs.getString("billing_month"));
                    m.put("unitsKwh", rs.getDouble("units_kwh"));
                    m.put("peakHour", rs.getInt("peak_hour"));
                    m.put("peakLoadKw", rs.getDouble("peak_load_kw"));
                    m.put("efficiencyScore", rs.getInt("efficiency_score"));
                    m.put("simulated", rs.getBoolean("is_simulated"));
                    list.add(m);
                }
            }
        }
        return list;
    }

    public List<Map<String, Object>> getMeterReport() throws SQLException {
        String sql = "SELECT m.id, m.meter_code, m.meter_type, m.status, m.current_reading_kwh, " +
                "COALESCE(c.full_name, 'Unassigned') AS customer_name, " +
                "COALESCE(SUM(cr.units_kwh), 0) AS logged_units, " +
                "COALESCE(MAX(cr.peak_load_kw), 0) AS peak_load_kw " +
                "FROM meters m " +
                "LEFT JOIN customers c ON m.customer_id = c.id " +
                "LEFT JOIN consumption_records cr ON m.id = cr.meter_id " +
                "GROUP BY m.id, m.meter_code, m.meter_type, m.status, m.current_reading_kwh, c.full_name " +
                "ORDER BY m.id ASC";
        List<Map<String, Object>> list = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("meterId", rs.getInt("id"));
                m.put("meterCode", rs.getString("meter_code"));
                m.put("meterType", rs.getString("meter_type"));
                m.put("status", rs.getString("status"));
                m.put("currentReadingKwh", rs.getDouble("current_reading_kwh"));
                m.put("customerName", rs.getString("customer_name"));
                m.put("loggedUnits", Math.round(rs.getDouble("logged_units") * 100.0) / 100.0);
                m.put("peakLoadKw", rs.getDouble("peak_load_kw"));
                list.add(m);
            }
        }
        return list;
    }
}
