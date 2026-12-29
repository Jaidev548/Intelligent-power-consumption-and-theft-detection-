package com.power.util;

import org.mindrot.jbcrypt.BCrypt;

import java.io.IOException;
import java.io.InputStream;
import java.sql.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Properties;

/**
 * Centralized JDBC connection manager supporting MySQL 8 with automatic
 * embedded H2 (MySQL compatibility mode) fallback when local MySQL is unavailable.
 */
public class DBConnection {

    private static final String H2_URL =
            "jdbc:h2:mem:intelligent_power_system;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1";

    private static String mysqlUrl =
            "jdbc:mysql://localhost:3306/intelligent_power_system?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC";
    private static String mysqlUser = "root";
    private static String mysqlPassword = "";
    private static boolean allowH2Fallback = true;

    private static volatile boolean useH2Fallback = false;
    private static volatile boolean h2Initialized = false;
    private static volatile String lastConnectionError = null;

    static {
        loadConfig();
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException e) {
            System.err.println("MySQL JDBC driver not found: " + e.getMessage());
        }
        try {
            Class.forName("org.h2.Driver");
        } catch (ClassNotFoundException e) {
            System.err.println("H2 JDBC driver not found: " + e.getMessage());
        }
    }

    private static void loadConfig() {
        Properties props = new Properties();
        try (InputStream in = DBConnection.class.getClassLoader().getResourceAsStream("db.properties")) {
            if (in != null) {
                props.load(in);
                mysqlUrl = props.getProperty("db.url", mysqlUrl).trim();
                mysqlUser = props.getProperty("db.username", mysqlUser).trim();
                mysqlPassword = props.getProperty("db.password", mysqlPassword);
                allowH2Fallback = Boolean.parseBoolean(props.getProperty("db.h2.fallback", "true").trim());
            }
        } catch (IOException e) {
            System.err.println("Failed to load db.properties, using defaults: " + e.getMessage());
        }
    }

    public static Connection getConnection() throws SQLException {
        if (!useH2Fallback) {
            try {
                return DriverManager.getConnection(mysqlUrl, mysqlUser, mysqlPassword);
            } catch (SQLException e) {
                lastConnectionError = e.getMessage();
                if (!allowH2Fallback) {
                    throw e;
                }
                System.err.println("[DBConnection] MySQL unavailable (" + e.getMessage()
                        + "). Switching to embedded H2 fallback (MySQL mode).");
                useH2Fallback = true;
            }
        }
        Connection conn = DriverManager.getConnection(H2_URL, "sa", "");
        if (!h2Initialized) {
            initializeH2Schema(conn);
        }
        return conn;
    }

    public static String getActiveDatabaseMode() {
        return useH2Fallback ? "H2 Embedded (MySQL Mode Fallback)" : "MySQL 8";
    }

    public static String getLastConnectionError() {
        return lastConnectionError;
    }

    public static boolean isUsingFallback() {
        return useH2Fallback;
    }

    private static synchronized void initializeH2Schema(Connection conn) throws SQLException {
        if (h2Initialized) {
            return;
        }
        try (Statement stmt = conn.createStatement()) {
            stmt.execute("CREATE TABLE IF NOT EXISTS users (" +
                    "id INT PRIMARY KEY AUTO_INCREMENT, " +
                    "username VARCHAR(60) NOT NULL UNIQUE, " +
                    "email VARCHAR(120) NOT NULL UNIQUE, " +
                    "password_hash VARCHAR(255) NOT NULL, " +
                    "full_name VARCHAR(120) NOT NULL, " +
                    "role VARCHAR(20) NOT NULL DEFAULT 'CUSTOMER', " +
                    "status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE', " +
                    "reset_token VARCHAR(100), " +
                    "reset_token_expiry TIMESTAMP, " +
                    "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP, " +
                    "updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP)");

            stmt.execute("CREATE TABLE IF NOT EXISTS customers (" +
                    "id INT PRIMARY KEY AUTO_INCREMENT, " +
                    "user_id INT UNIQUE, " +
                    "customer_code VARCHAR(30) NOT NULL UNIQUE, " +
                    "full_name VARCHAR(120) NOT NULL, " +
                    "email VARCHAR(120) NOT NULL UNIQUE, " +
                    "phone VARCHAR(25), " +
                    "address VARCHAR(255) NOT NULL, " +
                    "city VARCHAR(80) NOT NULL DEFAULT 'Bengaluru', " +
                    "pincode VARCHAR(15) NOT NULL DEFAULT '560001', " +
                    "connection_type VARCHAR(20) NOT NULL DEFAULT 'RESIDENTIAL', " +
                    "status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE', " +
                    "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP, " +
                    "updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP, " +
                    "FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE SET NULL)");

            stmt.execute("CREATE TABLE IF NOT EXISTS meters (" +
                    "id INT PRIMARY KEY AUTO_INCREMENT, " +
                    "meter_code VARCHAR(30) NOT NULL UNIQUE, " +
                    "customer_id INT, " +
                    "meter_type VARCHAR(20) NOT NULL DEFAULT 'RESIDENTIAL', " +
                    "location VARCHAR(150), " +
                    "nominal_voltage DECIMAL(8,2) NOT NULL DEFAULT 230.00, " +
                    "max_load_kw DECIMAL(8,2) NOT NULL DEFAULT 10.00, " +
                    "current_reading_kwh DECIMAL(12,2) NOT NULL DEFAULT 0.00, " +
                    "last_voltage DECIMAL(8,2) NOT NULL DEFAULT 230.00, " +
                    "last_current DECIMAL(8,2) NOT NULL DEFAULT 0.00, " +
                    "status VARCHAR(30) NOT NULL DEFAULT 'ACTIVE', " +
                    "installed_at DATE, " +
                    "last_reading_at TIMESTAMP, " +
                    "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP, " +
                    "FOREIGN KEY (customer_id) REFERENCES customers(id) ON DELETE SET NULL)");

            stmt.execute("CREATE TABLE IF NOT EXISTS meter_readings (" +
                    "id INT PRIMARY KEY AUTO_INCREMENT, " +
                    "meter_id INT NOT NULL, " +
                    "customer_id INT, " +
                    "previous_reading DECIMAL(12,2) NOT NULL, " +
                    "current_reading DECIMAL(12,2) NOT NULL, " +
                    "units_consumed DECIMAL(12,2) NOT NULL, " +
                    "supplied_energy_kwh DECIMAL(12,2) NOT NULL, " +
                    "voltage DECIMAL(8,2) NOT NULL, " +
                    "current_amp DECIMAL(8,2) NOT NULL, " +
                    "power_factor DECIMAL(4,2) NOT NULL DEFAULT 0.95, " +
                    "tamper_flag BOOLEAN NOT NULL DEFAULT FALSE, " +
                    "reading_source VARCHAR(30) NOT NULL DEFAULT 'SIMULATED_AUTO', " +
                    "recorded_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP, " +
                    "FOREIGN KEY (meter_id) REFERENCES meters(id) ON DELETE CASCADE, " +
                    "FOREIGN KEY (customer_id) REFERENCES customers(id) ON DELETE SET NULL)");

            stmt.execute("CREATE TABLE IF NOT EXISTS consumption_records (" +
                    "id INT PRIMARY KEY AUTO_INCREMENT, " +
                    "customer_id INT NOT NULL, " +
                    "meter_id INT NOT NULL, " +
                    "record_date DATE NOT NULL, " +
                    "billing_month VARCHAR(7) NOT NULL, " +
                    "units_kwh DECIMAL(12,2) NOT NULL, " +
                    "peak_hour INT NOT NULL DEFAULT 19, " +
                    "peak_load_kw DECIMAL(8,2) NOT NULL DEFAULT 2.50, " +
                    "efficiency_score INT NOT NULL DEFAULT 85, " +
                    "is_simulated BOOLEAN NOT NULL DEFAULT TRUE, " +
                    "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP, " +
                    "FOREIGN KEY (customer_id) REFERENCES customers(id) ON DELETE CASCADE, " +
                    "FOREIGN KEY (meter_id) REFERENCES meters(id) ON DELETE CASCADE)");

            stmt.execute("CREATE TABLE IF NOT EXISTS tariffs (" +
                    "id INT PRIMARY KEY AUTO_INCREMENT, " +
                    "tariff_name VARCHAR(80) NOT NULL, " +
                    "connection_type VARCHAR(20) NOT NULL UNIQUE, " +
                    "rate_per_kwh DECIMAL(8,2) NOT NULL, " +
                    "fixed_charge DECIMAL(8,2) NOT NULL, " +
                    "additional_charge DECIMAL(8,2) NOT NULL DEFAULT 0.00, " +
                    "tax_percent DECIMAL(5,2) NOT NULL DEFAULT 5.00, " +
                    "tolerance_percent DECIMAL(5,2) NOT NULL DEFAULT 15.00, " +
                    "drop_threshold_percent DECIMAL(5,2) NOT NULL DEFAULT 45.00, " +
                    "spike_multiplier DECIMAL(5,2) NOT NULL DEFAULT 2.50, " +
                    "is_demo_tariff BOOLEAN NOT NULL DEFAULT TRUE, " +
                    "updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP)");

            stmt.execute("CREATE TABLE IF NOT EXISTS electricity_bills (" +
                    "id INT PRIMARY KEY AUTO_INCREMENT, " +
                    "bill_number VARCHAR(40) NOT NULL UNIQUE, " +
                    "customer_id INT NOT NULL, " +
                    "meter_id INT NOT NULL, " +
                    "billing_month VARCHAR(7) NOT NULL, " +
                    "units_consumed DECIMAL(12,2) NOT NULL, " +
                    "rate_per_kwh DECIMAL(8,2) NOT NULL, " +
                    "energy_charge DECIMAL(12,2) NOT NULL, " +
                    "fixed_charge DECIMAL(12,2) NOT NULL, " +
                    "additional_charge DECIMAL(12,2) NOT NULL DEFAULT 0.00, " +
                    "tax_amount DECIMAL(12,2) NOT NULL, " +
                    "total_amount DECIMAL(12,2) NOT NULL, " +
                    "status VARCHAR(20) NOT NULL DEFAULT 'UNPAID', " +
                    "due_date DATE NOT NULL, " +
                    "generated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP, " +
                    "paid_at TIMESTAMP, " +
                    "FOREIGN KEY (customer_id) REFERENCES customers(id) ON DELETE CASCADE, " +
                    "FOREIGN KEY (meter_id) REFERENCES meters(id) ON DELETE CASCADE)");

            stmt.execute("CREATE TABLE IF NOT EXISTS payments (" +
                    "id INT PRIMARY KEY AUTO_INCREMENT, " +
                    "bill_id INT NOT NULL, " +
                    "customer_id INT NOT NULL, " +
                    "receipt_number VARCHAR(40) NOT NULL UNIQUE, " +
                    "amount DECIMAL(12,2) NOT NULL, " +
                    "payment_method VARCHAR(30) NOT NULL, " +
                    "transaction_ref VARCHAR(60) NOT NULL, " +
                    "payment_status VARCHAR(20) NOT NULL DEFAULT 'SUCCESS', " +
                    "paid_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP, " +
                    "FOREIGN KEY (bill_id) REFERENCES electricity_bills(id) ON DELETE CASCADE, " +
                    "FOREIGN KEY (customer_id) REFERENCES customers(id) ON DELETE CASCADE)");

            stmt.execute("CREATE TABLE IF NOT EXISTS theft_alerts (" +
                    "id INT PRIMARY KEY AUTO_INCREMENT, " +
                    "meter_id INT NOT NULL, " +
                    "customer_id INT, " +
                    "reading_id INT, " +
                    "detection_type VARCHAR(80) NOT NULL, " +
                    "previous_reading DECIMAL(12,2) NOT NULL, " +
                    "current_reading DECIMAL(12,2) NOT NULL, " +
                    "difference_kwh DECIMAL(12,2) NOT NULL, " +
                    "variance_percent DECIMAL(6,2) NOT NULL DEFAULT 0.00, " +
                    "severity VARCHAR(20) NOT NULL DEFAULT 'MEDIUM', " +
                    "investigation_status VARCHAR(30) NOT NULL DEFAULT 'Suspicious', " +
                    "description TEXT NOT NULL, " +
                    "admin_remarks TEXT, " +
                    "detected_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP, " +
                    "updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP, " +
                    "FOREIGN KEY (meter_id) REFERENCES meters(id) ON DELETE CASCADE, " +
                    "FOREIGN KEY (customer_id) REFERENCES customers(id) ON DELETE SET NULL, " +
                    "FOREIGN KEY (reading_id) REFERENCES meter_readings(id) ON DELETE SET NULL)");

            stmt.execute("CREATE TABLE IF NOT EXISTS notifications (" +
                    "id INT PRIMARY KEY AUTO_INCREMENT, " +
                    "user_id INT, " +
                    "target_role VARCHAR(20) NOT NULL DEFAULT 'ALL', " +
                    "category VARCHAR(30) NOT NULL, " +
                    "title VARCHAR(140) NOT NULL, " +
                    "message TEXT NOT NULL, " +
                    "severity VARCHAR(20) NOT NULL DEFAULT 'INFO', " +
                    "is_read BOOLEAN NOT NULL DEFAULT FALSE, " +
                    "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP, " +
                    "FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE)");

            stmt.execute("CREATE TABLE IF NOT EXISTS admin_activity_logs (" +
                    "id INT PRIMARY KEY AUTO_INCREMENT, " +
                    "admin_user_id INT, " +
                    "admin_name VARCHAR(120) NOT NULL, " +
                    "action_type VARCHAR(60) NOT NULL, " +
                    "target_entity VARCHAR(60), " +
                    "details TEXT NOT NULL, " +
                    "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP, " +
                    "FOREIGN KEY (admin_user_id) REFERENCES users(id) ON DELETE SET NULL)");

            try (ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM users")) {
                if (rs.next() && rs.getInt(1) == 0) {
                    seedH2Data(conn);
                }
            }
        }
        h2Initialized = true;
    }

    private static void seedH2Data(Connection conn) throws SQLException {
        String adminHash = BCrypt.hashpw("admin123", BCrypt.gensalt(10));
        String custHash = BCrypt.hashpw("customer123", BCrypt.gensalt(10));
        LocalDate today = LocalDate.now();
        String curMonth = today.format(DateTimeFormatter.ofPattern("yyyy-MM"));
        String prevMonth = today.minusMonths(1).format(DateTimeFormatter.ofPattern("yyyy-MM"));
        Timestamp nowTs = Timestamp.valueOf(LocalDateTime.now());

        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO users (username, email, password_hash, full_name, role, status) VALUES (?, ?, ?, ?, ?, ?)")) {
            Object[][] users = {
                    {"admin", "admin@powergrid.io", adminHash, "Dr. Arjun Verma (Grid Admin)", "ADMIN", "ACTIVE"},
                    {"aarav.sharma", "aarav@powergrid.io", custHash, "Aarav Sharma", "CUSTOMER", "ACTIVE"},
                    {"priya.nair", "priya@powergrid.io", custHash, "Priya Nair", "CUSTOMER", "ACTIVE"},
                    {"rohan.mehta", "rohan@powergrid.io", custHash, "Rohan Mehta (Apex Retail)", "CUSTOMER", "ACTIVE"},
                    {"sneha.iyer", "sneha@powergrid.io", custHash, "Sneha Iyer", "CUSTOMER", "ACTIVE"},
                    {"vikram.rao", "vikram@powergrid.io", custHash, "Vikram Rao (Orion Fab)", "CUSTOMER", "ACTIVE"}
            };
            for (Object[] u : users) {
                for (int i = 0; i < u.length; i++) ps.setObject(i + 1, u[i]);
                ps.executeUpdate();
            }
        }

        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO customers (user_id, customer_code, full_name, email, phone, address, city, pincode, connection_type, status) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
            Object[][] custs = {
                    {2, "CUST-1001", "Aarav Sharma", "aarav@powergrid.io", "+91-9845011223", "42 Indiranagar 100ft Rd", "Bengaluru", "560038", "RESIDENTIAL", "ACTIVE"},
                    {3, "CUST-1002", "Priya Nair", "priya@powergrid.io", "+91-9845022334", "18 Koramangala 4th Block", "Bengaluru", "560034", "RESIDENTIAL", "ACTIVE"},
                    {4, "CUST-1003", "Rohan Mehta (Apex Retail)", "rohan@powergrid.io", "+91-9845033445", "77 MG Road Commercial Plaza", "Bengaluru", "560001", "COMMERCIAL", "ACTIVE"},
                    {5, "CUST-1004", "Sneha Iyer", "sneha@powergrid.io", "+91-9845044556", "9 Jayanagar 3rd Block", "Bengaluru", "560011", "RESIDENTIAL", "ACTIVE"},
                    {6, "CUST-1005", "Vikram Rao (Orion Fab)", "vikram@powergrid.io", "+91-9845055667", "Plot 14 Peenya Industrial Area", "Bengaluru", "560058", "INDUSTRIAL", "ACTIVE"}
            };
            for (Object[] c : custs) {
                for (int i = 0; i < c.length; i++) ps.setObject(i + 1, c[i]);
                ps.executeUpdate();
            }
        }

        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO meters (meter_code, customer_id, meter_type, location, nominal_voltage, max_load_kw, current_reading_kwh, last_voltage, last_current, status, installed_at, last_reading_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
            Object[][] meters = {
                    {"MTR-1001", 1, "RESIDENTIAL", "Indiranagar Feeder A-12", 230.00, 8.00, 1420.50, 231.40, 6.20, "ACTIVE", Date.valueOf(today.minusMonths(8)), nowTs},
                    {"MTR-1002", 2, "RESIDENTIAL", "Koramangala Feeder B-04", 230.00, 8.00, 985.20, 228.90, 4.10, "SUSPICIOUS", Date.valueOf(today.minusMonths(7)), nowTs},
                    {"MTR-1003", 3, "COMMERCIAL", "MG Road Sub-Station C-09", 230.00, 25.00, 4890.00, 232.10, 18.40, "ACTIVE", Date.valueOf(today.minusMonths(10)), nowTs},
                    {"MTR-1004", 4, "RESIDENTIAL", "Jayanagar Feeder D-02", 230.00, 6.00, 610.00, 0.00, 0.00, "DISCONNECTED", Date.valueOf(today.minusMonths(6)), Timestamp.valueOf(LocalDateTime.now().minusDays(3))},
                    {"MTR-1005", 5, "INDUSTRIAL", "Peenya HT Line E-19", 415.00, 75.00, 18450.00, 413.50, 44.80, "SUSPICIOUS", Date.valueOf(today.minusMonths(11)), nowTs},
                    {"MTR-1006", null, "RESIDENTIAL", "Spare Pool Warehouse", 230.00, 8.00, 0.00, 230.00, 0.00, "INACTIVE", Date.valueOf(today.minusMonths(1)), null}
            };
            for (Object[] m : meters) {
                for (int i = 0; i < m.length; i++) ps.setObject(i + 1, m[i]);
                ps.executeUpdate();
            }
        }

        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO tariffs (tariff_name, connection_type, rate_per_kwh, fixed_charge, additional_charge, tax_percent, tolerance_percent, drop_threshold_percent, spike_multiplier, is_demo_tariff) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
            Object[][] tariffs = {
                    {"Demo Residential Smart Tariff", "RESIDENTIAL", 6.50, 120.00, 35.00, 5.00, 15.00, 45.00, 2.50, true},
                    {"Demo Commercial Smart Tariff", "COMMERCIAL", 8.75, 350.00, 95.00, 8.00, 12.00, 40.00, 2.30, true},
                    {"Demo Industrial Smart Tariff", "INDUSTRIAL", 10.25, 850.00, 240.00, 10.00, 10.00, 35.00, 2.10, true}
            };
            for (Object[] t : tariffs) {
                for (int i = 0; i < t.length; i++) ps.setObject(i + 1, t[i]);
                ps.executeUpdate();
            }
        }

        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO meter_readings (meter_id, customer_id, previous_reading, current_reading, units_consumed, supplied_energy_kwh, voltage, current_amp, power_factor, tamper_flag, reading_source, recorded_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
            Object[][] readings = {
                    {1, 1, 1398.00, 1420.50, 22.50, 23.10, 231.40, 6.20, 0.96, false, "SIMULATED_AUTO", Timestamp.valueOf(LocalDateTime.now().minusHours(2))},
                    {2, 2, 976.00, 985.20, 9.20, 28.50, 219.20, 1.90, 0.84, true, "SIMULATED_AUTO", Timestamp.valueOf(LocalDateTime.now().minusHours(1))},
                    {3, 3, 4815.00, 4890.00, 75.00, 77.20, 232.10, 18.40, 0.97, false, "SIMULATED_AUTO", Timestamp.valueOf(LocalDateTime.now().minusHours(3))},
                    {4, 4, 610.00, 610.00, 0.00, 14.00, 0.00, 0.00, 0.00, false, "SIMULATED_AUTO", Timestamp.valueOf(LocalDateTime.now().minusDays(1))},
                    {5, 5, 18385.00, 18450.00, 65.00, 100.00, 398.40, 16.80, 0.81, true, "TAMPER_TEST", Timestamp.valueOf(LocalDateTime.now().minusMinutes(30))}
            };
            for (Object[] r : readings) {
                for (int i = 0; i < r.length; i++) ps.setObject(i + 1, r[i]);
                ps.executeUpdate();
            }
        }

        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO consumption_records (customer_id, meter_id, record_date, billing_month, units_kwh, peak_hour, peak_load_kw, efficiency_score, is_simulated) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
            Object[][] cons = {
                    {1, 1, Date.valueOf(today.minusDays(6)), curMonth, 18.40, 19, 3.20, 91, true},
                    {1, 1, Date.valueOf(today.minusDays(5)), curMonth, 21.10, 20, 3.60, 89, true},
                    {1, 1, Date.valueOf(today.minusDays(4)), curMonth, 19.70, 19, 3.10, 90, true},
                    {1, 1, Date.valueOf(today.minusDays(3)), curMonth, 24.30, 21, 4.10, 84, true},
                    {1, 1, Date.valueOf(today.minusDays(2)), curMonth, 20.80, 19, 3.40, 88, true},
                    {1, 1, Date.valueOf(today.minusDays(1)), curMonth, 22.50, 20, 3.80, 87, true},
                    {2, 2, Date.valueOf(today.minusDays(3)), curMonth, 27.00, 20, 4.40, 78, true},
                    {2, 2, Date.valueOf(today.minusDays(2)), curMonth, 25.40, 19, 4.10, 79, true},
                    {2, 2, Date.valueOf(today.minusDays(1)), curMonth, 9.20, 22, 1.40, 56, true},
                    {3, 3, Date.valueOf(today.minusDays(2)), curMonth, 72.50, 15, 11.80, 86, true},
                    {3, 3, Date.valueOf(today.minusDays(1)), curMonth, 75.00, 16, 12.10, 85, true},
                    {5, 5, Date.valueOf(today.minusDays(2)), curMonth, 192.00, 14, 34.50, 74, true},
                    {5, 5, Date.valueOf(today.minusDays(1)), curMonth, 65.00, 14, 15.20, 48, true},
                    {1, 1, Date.valueOf(today.minusMonths(1)), prevMonth, 345.00, 20, 4.20, 88, true},
                    {2, 2, Date.valueOf(today.minusMonths(1)), prevMonth, 410.00, 21, 4.80, 80, true},
                    {3, 3, Date.valueOf(today.minusMonths(1)), prevMonth, 1820.00, 15, 13.40, 84, true},
                    {5, 5, Date.valueOf(today.minusMonths(1)), prevMonth, 4250.00, 14, 38.00, 76, true}
            };
            for (Object[] c : cons) {
                for (int i = 0; i < c.length; i++) ps.setObject(i + 1, c[i]);
                ps.executeUpdate();
            }
        }

        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO electricity_bills (bill_number, customer_id, meter_id, billing_month, units_consumed, rate_per_kwh, energy_charge, fixed_charge, additional_charge, tax_amount, total_amount, status, due_date, paid_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
            Object[][] bills = {
                    {"BILL-PREV-1001", 1, 1, prevMonth, 345.00, 6.50, 2242.50, 120.00, 35.00, 119.88, 2517.38, "PAID", Date.valueOf(today.minusDays(10)), Timestamp.valueOf(LocalDateTime.now().minusDays(12))},
                    {"BILL-PREV-1002", 2, 2, prevMonth, 410.00, 6.50, 2665.00, 120.00, 35.00, 141.00, 2961.00, "UNPAID", Date.valueOf(today.plusDays(5)), null},
                    {"BILL-PREV-1003", 3, 3, prevMonth, 1820.00, 8.75, 15925.00, 350.00, 95.00, 1309.60, 17679.60, "PAID", Date.valueOf(today.minusDays(8)), Timestamp.valueOf(LocalDateTime.now().minusDays(9))},
                    {"BILL-PREV-1005", 5, 5, prevMonth, 4250.00, 10.25, 43562.50, 850.00, 240.00, 4465.25, 49117.75, "UNPAID", Date.valueOf(today.plusDays(4)), null}
            };
            for (Object[] b : bills) {
                for (int i = 0; i < b.length; i++) ps.setObject(i + 1, b[i]);
                ps.executeUpdate();
            }
        }

        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO payments (bill_id, customer_id, receipt_number, amount, payment_method, transaction_ref, payment_status, paid_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)")) {
            ps.setInt(1, 1); ps.setInt(2, 1); ps.setString(3, "RCPT-900101"); ps.setDouble(4, 2517.38);
            ps.setString(5, "UPI"); ps.setString(6, "TXN-UPI-7748291"); ps.setString(7, "SUCCESS");
            ps.setTimestamp(8, Timestamp.valueOf(LocalDateTime.now().minusDays(12))); ps.executeUpdate();

            ps.setInt(1, 3); ps.setInt(2, 3); ps.setString(3, "RCPT-900102"); ps.setDouble(4, 17679.60);
            ps.setString(5, "NET_BANKING"); ps.setString(6, "TXN-NB-9920144"); ps.setString(7, "SUCCESS");
            ps.setTimestamp(8, Timestamp.valueOf(LocalDateTime.now().minusDays(9))); ps.executeUpdate();
        }

        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO theft_alerts (meter_id, customer_id, reading_id, detection_type, previous_reading, current_reading, difference_kwh, variance_percent, severity, investigation_status, description, admin_remarks) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
            Object[][] alerts = {
                    {5, 5, 5, "Supplied vs Recorded Mismatch", 18385.00, 18450.00, 35.00, 35.00, "CRITICAL", "Under Investigation", "Simulated distribution input was 100.00 kWh while recorded meter consumption was 65.00 kWh (35.0% loss, exceeding 10.0% industrial tolerance).", "Field inspection team scheduled for Peenya HT Line E-19."},
                    {2, 2, 2, "Sudden Abnormal Consumption Drop", 976.00, 985.20, 19.30, 67.72, "HIGH", "Suspicious", "Recorded consumption dropped sharply to 9.20 kWh against 26.20 kWh historical baseline and 28.50 kWh supplied energy; tamper seal bit flagged.", "Awaiting automated re-poll verification."},
                    {4, 4, 4, "Suspicious Zero-Consumption Pattern", 610.00, 610.00, 14.00, 100.00, "MEDIUM", "Confirmed", "Zero recorded units while feeder reported 14.00 kWh downstream draw; meter bypass confirmed during audit.", "Meter disconnected pending compliance regularization."}
            };
            for (Object[] a : alerts) {
                for (int i = 0; i < a.length; i++) ps.setObject(i + 1, a[i]);
                ps.executeUpdate();
            }
        }

        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO notifications (user_id, target_role, category, title, message, severity, is_read) VALUES (?, ?, ?, ?, ?, ?, ?)")) {
            Object[][] notifs = {
                    {1, "ADMIN", "THEFT", "Critical Energy Mismatch on MTR-1005", "Distribution input 100 kWh vs recorded 65 kWh (35% variance) detected on Orion Fab.", "CRITICAL", false},
                    {1, "ADMIN", "ABNORMAL_READING", "Tamper & Drop Flag on MTR-1002", "Priya Nair smart meter recorded sudden 67.7% consumption drop with tamper bit active.", "WARNING", false},
                    {3, "CUSTOMER", "UNPAID_BILL", "Monthly Electricity Bill Due", "Your electricity bill BILL-PREV-1002 for Rs. 2,961.00 is unpaid. Please clear before due date.", "WARNING", false},
                    {3, "CUSTOMER", "ABNORMAL_READING", "Abnormal Meter Activity Alert", "An unusual consumption drop was flagged on MTR-1002 for verification.", "WARNING", false},
                    {2, "CUSTOMER", "SYSTEM", "Smart Meter Online & Verified", "Your residential smart meter MTR-1001 is operating within optimal efficiency (89/100).", "INFO", true}
            };
            for (Object[] n : notifs) {
                for (int i = 0; i < n.length; i++) ps.setObject(i + 1, n[i]);
                ps.executeUpdate();
            }
        }

        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO admin_activity_logs (admin_user_id, admin_name, action_type, target_entity, details) VALUES (?, ?, ?, ?, ?)")) {
            ps.setInt(1, 1); ps.setString(2, "Dr. Arjun Verma (Grid Admin)"); ps.setString(3, "SYSTEM_INIT");
            ps.setString(4, "Database"); ps.setString(5, "Initialized Intelligent Power Consumption & Theft Detection System dataset.");
            ps.executeUpdate();

            ps.setInt(1, 1); ps.setString(2, "Dr. Arjun Verma (Grid Admin)"); ps.setString(3, "THEFT_REVIEW");
            ps.setString(4, "MTR-1005"); ps.setString(5, "Escalated Supplied vs Recorded Mismatch alert on MTR-1005 to Under Investigation.");
            ps.executeUpdate();

            ps.setInt(1, 1); ps.setString(2, "Dr. Arjun Verma (Grid Admin)"); ps.setString(3, "METER_DISCONNECT");
            ps.setString(4, "MTR-1004"); ps.setString(5, "Marked MTR-1004 as DISCONNECTED following confirmed bypass audit.");
            ps.executeUpdate();
        }
    }

    public static void closeQuietly(AutoCloseable resource) {
        if (resource != null) {
            try {
                resource.close();
            } catch (Exception ignored) {
            }
        }
    }
}
