package com.power.dao;

import com.power.model.ElectricityBill;
import com.power.model.Payment;
import com.power.util.DBConnection;

import java.sql.*;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class BillDAO {

    public List<ElectricityBill> findAll(String statusFilter) throws SQLException {
        StringBuilder sql = new StringBuilder(
                "SELECT b.*, c.full_name AS customer_name, c.customer_code, c.address AS customer_address, " +
                "m.meter_code, p.receipt_number, p.payment_method " +
                "FROM electricity_bills b " +
                "JOIN customers c ON b.customer_id = c.id " +
                "JOIN meters m ON b.meter_id = m.id " +
                "LEFT JOIN payments p ON b.id = p.bill_id ");
        boolean hasStatus = statusFilter != null && !statusFilter.trim().isEmpty() && !"ALL".equalsIgnoreCase(statusFilter);
        if (hasStatus) {
            sql.append("WHERE UPPER(b.status) = UPPER(?) ");
        }
        sql.append("ORDER BY b.generated_at DESC, b.id DESC");

        List<ElectricityBill> list = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            if (hasStatus) ps.setString(1, statusFilter.trim());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(mapRow(rs));
            }
        }
        return list;
    }

    public List<ElectricityBill> findByCustomerId(int customerId) throws SQLException {
        String sql = "SELECT b.*, c.full_name AS customer_name, c.customer_code, c.address AS customer_address, " +
                "m.meter_code, p.receipt_number, p.payment_method " +
                "FROM electricity_bills b " +
                "JOIN customers c ON b.customer_id = c.id " +
                "JOIN meters m ON b.meter_id = m.id " +
                "LEFT JOIN payments p ON b.id = p.bill_id " +
                "WHERE b.customer_id = ? ORDER BY b.generated_at DESC, b.id DESC";
        List<ElectricityBill> list = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, customerId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(mapRow(rs));
            }
        }
        return list;
    }

    public ElectricityBill findById(int billId) throws SQLException {
        String sql = "SELECT b.*, c.full_name AS customer_name, c.customer_code, c.address AS customer_address, " +
                "m.meter_code, p.receipt_number, p.payment_method " +
                "FROM electricity_bills b " +
                "JOIN customers c ON b.customer_id = c.id " +
                "JOIN meters m ON b.meter_id = m.id " +
                "LEFT JOIN payments p ON b.id = p.bill_id " +
                "WHERE b.id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, billId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return mapRow(rs);
            }
        }
        return null;
    }

    public boolean existsForCustomerMonth(int customerId, String billingMonth) throws SQLException {
        String sql = "SELECT COUNT(*) FROM electricity_bills WHERE customer_id = ? AND billing_month = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, customerId);
            ps.setString(2, billingMonth);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getInt(1) > 0;
            }
        }
    }

    public int createBill(ElectricityBill b) throws SQLException {
        String sql = "INSERT INTO electricity_bills (bill_number, customer_id, meter_id, billing_month, units_consumed, " +
                "rate_per_kwh, energy_charge, fixed_charge, additional_charge, tax_amount, total_amount, status, due_date) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, b.getBillNumber());
            ps.setInt(2, b.getCustomerId());
            ps.setInt(3, b.getMeterId());
            ps.setString(4, b.getBillingMonth());
            ps.setDouble(5, b.getUnitsConsumed());
            ps.setDouble(6, b.getRatePerKwh());
            ps.setDouble(7, b.getEnergyCharge());
            ps.setDouble(8, b.getFixedCharge());
            ps.setDouble(9, b.getAdditionalCharge());
            ps.setDouble(10, b.getTaxAmount());
            ps.setDouble(11, b.getTotalAmount());
            ps.setString(12, b.getStatus() != null ? b.getStatus() : "UNPAID");
            ps.setDate(13, b.getDueDate());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) return keys.getInt(1);
            }
        }
        return -1;
    }

    public Payment markPaid(int billId, int customerId, double amount, String method) throws SQLException {
        Timestamp now = new Timestamp(System.currentTimeMillis());
        String receiptNo = "RCPT-" + (100000 + (int) (Math.random() * 899999));
        String txnRef = "TXN-" + method.toUpperCase() + "-" + (System.currentTimeMillis() % 10000000L);

        try (Connection conn = DBConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE electricity_bills SET status = 'PAID', paid_at = ? WHERE id = ?")) {
                    ps.setTimestamp(1, now);
                    ps.setInt(2, billId);
                    ps.executeUpdate();
                }

                Payment payment = new Payment();
                payment.setBillId(billId);
                payment.setCustomerId(customerId);
                payment.setReceiptNumber(receiptNo);
                payment.setAmount(amount);
                payment.setPaymentMethod(method);
                payment.setTransactionRef(txnRef);
                payment.setPaymentStatus("SUCCESS");
                payment.setPaidAt(now);

                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO payments (bill_id, customer_id, receipt_number, amount, payment_method, transaction_ref, payment_status, paid_at) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?)", Statement.RETURN_GENERATED_KEYS)) {
                    ps.setInt(1, billId);
                    ps.setInt(2, customerId);
                    ps.setString(3, receiptNo);
                    ps.setDouble(4, amount);
                    ps.setString(5, method);
                    ps.setString(6, txnRef);
                    ps.setString(7, "SUCCESS");
                    ps.setTimestamp(8, now);
                    ps.executeUpdate();
                    try (ResultSet keys = ps.getGeneratedKeys()) {
                        if (keys.next()) payment.setId(keys.getInt(1));
                    }
                }
                conn.commit();
                return payment;
            } catch (SQLException ex) {
                conn.rollback();
                throw ex;
            } finally {
                conn.setAutoCommit(true);
            }
        }
    }

    public Map<String, Object> getSummaryStats() throws SQLException {
        Map<String, Object> stats = new LinkedHashMap<>();
        String sql = "SELECT COUNT(*) AS total_bills, " +
                "COALESCE(SUM(CASE WHEN status = 'PAID' THEN total_amount ELSE 0 END), 0) AS total_revenue, " +
                "COALESCE(SUM(CASE WHEN status <> 'PAID' THEN total_amount ELSE 0 END), 0) AS pending_amount " +
                "FROM electricity_bills";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                stats.put("totalBills", rs.getInt("total_bills"));
                stats.put("totalRevenue", Math.round(rs.getDouble("total_revenue") * 100.0) / 100.0);
                stats.put("pendingAmount", Math.round(rs.getDouble("pending_amount") * 100.0) / 100.0);
            }
        }
        return stats;
    }

    private ElectricityBill mapRow(ResultSet rs) throws SQLException {
        ElectricityBill b = new ElectricityBill();
        b.setId(rs.getInt("id"));
        b.setBillNumber(rs.getString("bill_number"));
        b.setCustomerId(rs.getInt("customer_id"));
        b.setCustomerName(rs.getString("customer_name"));
        b.setCustomerCode(rs.getString("customer_code"));
        b.setCustomerAddress(rs.getString("customer_address"));
        b.setMeterId(rs.getInt("meter_id"));
        b.setMeterCode(rs.getString("meter_code"));
        b.setBillingMonth(rs.getString("billing_month"));
        b.setUnitsConsumed(rs.getDouble("units_consumed"));
        b.setRatePerKwh(rs.getDouble("rate_per_kwh"));
        b.setEnergyCharge(rs.getDouble("energy_charge"));
        b.setFixedCharge(rs.getDouble("fixed_charge"));
        b.setAdditionalCharge(rs.getDouble("additional_charge"));
        b.setTaxAmount(rs.getDouble("tax_amount"));
        b.setTotalAmount(rs.getDouble("total_amount"));
        b.setStatus(rs.getString("status"));
        b.setDueDate(rs.getDate("due_date"));
        b.setGeneratedAt(rs.getTimestamp("generated_at"));
        b.setPaidAt(rs.getTimestamp("paid_at"));
        b.setReceiptNumber(rs.getString("receipt_number"));
        b.setPaymentMethod(rs.getString("payment_method"));
        return b;
    }
}
