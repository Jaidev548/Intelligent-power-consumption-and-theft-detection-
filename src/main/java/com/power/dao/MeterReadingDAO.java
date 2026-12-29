package com.power.dao;

import com.power.model.MeterReading;
import com.power.util.DBConnection;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class MeterReadingDAO {

    public int insertReading(MeterReading r) throws SQLException {
        String sql = "INSERT INTO meter_readings (meter_id, customer_id, previous_reading, current_reading, units_consumed, " +
                "supplied_energy_kwh, voltage, current_amp, power_factor, tamper_flag, reading_source, recorded_at) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, r.getMeterId());
            if (r.getCustomerId() != null && r.getCustomerId() > 0) ps.setInt(2, r.getCustomerId());
            else ps.setNull(2, Types.INTEGER);
            ps.setDouble(3, r.getPreviousReading());
            ps.setDouble(4, r.getCurrentReading());
            ps.setDouble(5, r.getUnitsConsumed());
            ps.setDouble(6, r.getSuppliedEnergyKwh());
            ps.setDouble(7, r.getVoltage());
            ps.setDouble(8, r.getCurrentAmp());
            ps.setDouble(9, r.getPowerFactor());
            ps.setBoolean(10, r.isTamperFlag());
            ps.setString(11, r.getReadingSource() != null ? r.getReadingSource() : "SIMULATED_AUTO");
            ps.setTimestamp(12, r.getRecordedAt() != null ? r.getRecordedAt() : new Timestamp(System.currentTimeMillis()));
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) return keys.getInt(1);
            }
        }
        return -1;
    }

    public List<MeterReading> findRecent(Integer meterId, int limit) throws SQLException {
        StringBuilder sql = new StringBuilder(
                "SELECT mr.*, m.meter_code, c.full_name AS customer_name " +
                "FROM meter_readings mr " +
                "JOIN meters m ON mr.meter_id = m.id " +
                "LEFT JOIN customers c ON mr.customer_id = c.id ");
        if (meterId != null && meterId > 0) {
            sql.append("WHERE mr.meter_id = ? ");
        }
        sql.append("ORDER BY mr.recorded_at DESC, mr.id DESC LIMIT ?");

        List<MeterReading> list = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            int idx = 1;
            if (meterId != null && meterId > 0) {
                ps.setInt(idx++, meterId);
            }
            ps.setInt(idx, Math.max(1, limit));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(mapRow(rs));
            }
        }
        return list;
    }

    public List<MeterReading> findByCustomerId(int customerId, int limit) throws SQLException {
        String sql = "SELECT mr.*, m.meter_code, c.full_name AS customer_name " +
                "FROM meter_readings mr " +
                "JOIN meters m ON mr.meter_id = m.id " +
                "LEFT JOIN customers c ON mr.customer_id = c.id " +
                "WHERE mr.customer_id = ? ORDER BY mr.recorded_at DESC, mr.id DESC LIMIT ?";
        List<MeterReading> list = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, customerId);
            ps.setInt(2, Math.max(1, limit));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(mapRow(rs));
            }
        }
        return list;
    }

    public double getHistoricalAverageUnits(int meterId) throws SQLException {
        String sql = "SELECT AVG(units_consumed) FROM meter_readings WHERE meter_id = ? AND units_consumed > 0";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, meterId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getDouble(1);
            }
        }
        return 0.0;
    }

    public MeterReading findLatestForMeter(int meterId) throws SQLException {
        String sql = "SELECT mr.*, m.meter_code, c.full_name AS customer_name " +
                "FROM meter_readings mr " +
                "JOIN meters m ON mr.meter_id = m.id " +
                "LEFT JOIN customers c ON mr.customer_id = c.id " +
                "WHERE mr.meter_id = ? ORDER BY mr.recorded_at DESC, mr.id DESC LIMIT 1";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, meterId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return mapRow(rs);
            }
        }
        return null;
    }

    private MeterReading mapRow(ResultSet rs) throws SQLException {
        MeterReading r = new MeterReading();
        r.setId(rs.getInt("id"));
        r.setMeterId(rs.getInt("meter_id"));
        r.setMeterCode(rs.getString("meter_code"));
        int cid = rs.getInt("customer_id");
        r.setCustomerId(rs.wasNull() ? null : cid);
        r.setCustomerName(rs.getString("customer_name"));
        r.setPreviousReading(rs.getDouble("previous_reading"));
        r.setCurrentReading(rs.getDouble("current_reading"));
        r.setUnitsConsumed(rs.getDouble("units_consumed"));
        r.setSuppliedEnergyKwh(rs.getDouble("supplied_energy_kwh"));
        r.setVoltage(rs.getDouble("voltage"));
        r.setCurrentAmp(rs.getDouble("current_amp"));
        r.setPowerFactor(rs.getDouble("power_factor"));
        r.setTamperFlag(rs.getBoolean("tamper_flag"));
        r.setReadingSource(rs.getString("reading_source"));
        r.setRecordedAt(rs.getTimestamp("recorded_at"));
        return r;
    }
}
