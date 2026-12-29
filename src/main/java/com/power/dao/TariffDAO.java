package com.power.dao;

import com.power.model.Tariff;
import com.power.util.DBConnection;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class TariffDAO {

    public List<Tariff> findAll() throws SQLException {
        String sql = "SELECT * FROM tariffs ORDER BY id ASC";
        List<Tariff> list = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) list.add(mapRow(rs));
        }
        return list;
    }

    public Tariff findByConnectionType(String connectionType) throws SQLException {
        String sql = "SELECT * FROM tariffs WHERE UPPER(connection_type) = UPPER(?)";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, connectionType);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return mapRow(rs);
            }
        }
        return null;
    }

    public void updateTariff(Tariff t) throws SQLException {
        String sql = "UPDATE tariffs SET tariff_name = ?, rate_per_kwh = ?, fixed_charge = ?, additional_charge = ?, " +
                "tax_percent = ?, tolerance_percent = ?, drop_threshold_percent = ?, spike_multiplier = ?, updated_at = ? " +
                "WHERE id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, t.getTariffName());
            ps.setDouble(2, t.getRatePerKwh());
            ps.setDouble(3, t.getFixedCharge());
            ps.setDouble(4, t.getAdditionalCharge());
            ps.setDouble(5, t.getTaxPercent());
            ps.setDouble(6, t.getTolerancePercent());
            ps.setDouble(7, t.getDropThresholdPercent());
            ps.setDouble(8, t.getSpikeMultiplier());
            ps.setTimestamp(9, new Timestamp(System.currentTimeMillis()));
            ps.setInt(10, t.getId());
            ps.executeUpdate();
        }
    }

    private Tariff mapRow(ResultSet rs) throws SQLException {
        Tariff t = new Tariff();
        t.setId(rs.getInt("id"));
        t.setTariffName(rs.getString("tariff_name"));
        t.setConnectionType(rs.getString("connection_type"));
        t.setRatePerKwh(rs.getDouble("rate_per_kwh"));
        t.setFixedCharge(rs.getDouble("fixed_charge"));
        t.setAdditionalCharge(rs.getDouble("additional_charge"));
        t.setTaxPercent(rs.getDouble("tax_percent"));
        t.setTolerancePercent(rs.getDouble("tolerance_percent"));
        t.setDropThresholdPercent(rs.getDouble("drop_threshold_percent"));
        t.setSpikeMultiplier(rs.getDouble("spike_multiplier"));
        t.setDemoTariff(rs.getBoolean("is_demo_tariff"));
        t.setUpdatedAt(rs.getTimestamp("updated_at"));
        return t;
    }
}
