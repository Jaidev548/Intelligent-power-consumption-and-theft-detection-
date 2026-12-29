package com.power.dao;

import com.power.model.Notification;
import com.power.util.DBConnection;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class NotificationDAO {

    public void insert(Notification n) throws SQLException {
        String sql = "INSERT INTO notifications (user_id, target_role, category, title, message, severity, is_read) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?)";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            if (n.getUserId() != null) ps.setInt(1, n.getUserId());
            else ps.setNull(1, Types.INTEGER);
            ps.setString(2, n.getTargetRole() != null ? n.getTargetRole() : "ALL");
            ps.setString(3, n.getCategory());
            ps.setString(4, n.getTitle());
            ps.setString(5, n.getMessage());
            ps.setString(6, n.getSeverity() != null ? n.getSeverity() : "INFO");
            ps.setBoolean(7, n.isRead());
            ps.executeUpdate();
        }
    }

    public List<Notification> findForUser(int userId, String role, int limit) throws SQLException {
        String sql;
        if ("ADMIN".equalsIgnoreCase(role)) {
            sql = "SELECT * FROM notifications WHERE target_role IN ('ADMIN', 'ALL') OR user_id = ? " +
                  "ORDER BY created_at DESC, id DESC LIMIT ?";
        } else {
            sql = "SELECT * FROM notifications WHERE user_id = ? OR target_role = 'ALL' " +
                  "ORDER BY created_at DESC, id DESC LIMIT ?";
        }
        List<Notification> list = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.setInt(2, Math.max(1, limit));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(mapRow(rs));
            }
        }
        return list;
    }

    public int countUnread(int userId, String role) throws SQLException {
        String sql;
        if ("ADMIN".equalsIgnoreCase(role)) {
            sql = "SELECT COUNT(*) FROM notifications WHERE is_read = FALSE AND (target_role IN ('ADMIN', 'ALL') OR user_id = ?)";
        } else {
            sql = "SELECT COUNT(*) FROM notifications WHERE is_read = FALSE AND (user_id = ? OR target_role = 'ALL')";
        }
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    public void markRead(int notifId, int userId, String role) throws SQLException {
        String sql = "ADMIN".equalsIgnoreCase(role)
                ? "UPDATE notifications SET is_read = TRUE WHERE id = ?"
                : "UPDATE notifications SET is_read = TRUE WHERE id = ? AND (user_id = ? OR target_role = 'ALL')";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, notifId);
            if (!"ADMIN".equalsIgnoreCase(role)) ps.setInt(2, userId);
            ps.executeUpdate();
        }
    }

    public void markAllRead(int userId, String role) throws SQLException {
        String sql = "ADMIN".equalsIgnoreCase(role)
                ? "UPDATE notifications SET is_read = TRUE WHERE target_role IN ('ADMIN', 'ALL') OR user_id = ?"
                : "UPDATE notifications SET is_read = TRUE WHERE user_id = ? OR target_role = 'ALL'";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.executeUpdate();
        }
    }

    private Notification mapRow(ResultSet rs) throws SQLException {
        Notification n = new Notification();
        n.setId(rs.getInt("id"));
        int uid = rs.getInt("user_id");
        n.setUserId(rs.wasNull() ? null : uid);
        n.setTargetRole(rs.getString("target_role"));
        n.setCategory(rs.getString("category"));
        n.setTitle(rs.getString("title"));
        n.setMessage(rs.getString("message"));
        n.setSeverity(rs.getString("severity"));
        n.setRead(rs.getBoolean("is_read"));
        n.setCreatedAt(rs.getTimestamp("created_at"));
        return n;
    }
}
