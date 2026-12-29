package com.power.dao;

import com.power.model.AdminActivityLog;
import com.power.util.DBConnection;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class ActivityLogDAO {

    public void log(Integer adminUserId, String adminName, String actionType, String targetEntity, String details) {
        String sql = "INSERT INTO admin_activity_logs (admin_user_id, admin_name, action_type, target_entity, details) VALUES (?, ?, ?, ?, ?)";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            if (adminUserId != null) ps.setInt(1, adminUserId);
            else ps.setNull(1, Types.INTEGER);
            ps.setString(2, adminName != null ? adminName : "System");
            ps.setString(3, actionType);
            ps.setString(4, targetEntity);
            ps.setString(5, details);
            ps.executeUpdate();
        } catch (SQLException e) {
            System.err.println("[ActivityLogDAO] Failed to write log: " + e.getMessage());
        }
    }

    public List<AdminActivityLog> findRecent(int limit) throws SQLException {
        String sql = "SELECT * FROM admin_activity_logs ORDER BY created_at DESC, id DESC LIMIT ?";
        List<AdminActivityLog> list = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, Math.max(1, limit));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    AdminActivityLog l = new AdminActivityLog();
                    l.setId(rs.getInt("id"));
                    int aid = rs.getInt("admin_user_id");
                    l.setAdminUserId(rs.wasNull() ? null : aid);
                    l.setAdminName(rs.getString("admin_name"));
                    l.setActionType(rs.getString("action_type"));
                    l.setTargetEntity(rs.getString("target_entity"));
                    l.setDetails(rs.getString("details"));
                    l.setCreatedAt(rs.getTimestamp("created_at"));
                    list.add(l);
                }
            }
        }
        return list;
    }
}
