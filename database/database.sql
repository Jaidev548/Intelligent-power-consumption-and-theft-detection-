-- ============================================================================
-- INTELLIGENT POWER CONSUMPTION & THEFT DETECTION SYSTEM
-- Complete Normalized MySQL Database Schema & Sample Demonstration Data
-- Database Name: intelligent_power_system
-- ============================================================================

CREATE DATABASE IF NOT EXISTS intelligent_power_system;
USE intelligent_power_system;

-- Drop in reverse dependency order for clean re-import
DROP TABLE IF EXISTS admin_activity_logs;
DROP TABLE IF EXISTS notifications;
DROP TABLE IF EXISTS theft_alerts;
DROP TABLE IF EXISTS payments;
DROP TABLE IF EXISTS electricity_bills;
DROP TABLE IF EXISTS tariffs;
DROP TABLE IF EXISTS consumption_records;
DROP TABLE IF EXISTS meter_readings;
DROP TABLE IF EXISTS meters;
DROP TABLE IF EXISTS customers;
DROP TABLE IF EXISTS users;

-- 1. USERS TABLE
CREATE TABLE users (
    id INT PRIMARY KEY AUTO_INCREMENT,
    username VARCHAR(60) NOT NULL UNIQUE,
    email VARCHAR(120) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    full_name VARCHAR(120) NOT NULL,
    role VARCHAR(20) NOT NULL DEFAULT 'CUSTOMER',
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    reset_token VARCHAR(100) NULL,
    reset_token_expiry TIMESTAMP NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
);

CREATE INDEX idx_users_email ON users(email);
CREATE INDEX idx_users_role ON users(role);

-- 2. CUSTOMERS TABLE
CREATE TABLE customers (
    id INT PRIMARY KEY AUTO_INCREMENT,
    user_id INT UNIQUE NULL,
    customer_code VARCHAR(30) NOT NULL UNIQUE,
    full_name VARCHAR(120) NOT NULL,
    email VARCHAR(120) NOT NULL UNIQUE,
    phone VARCHAR(25),
    address VARCHAR(255) NOT NULL,
    city VARCHAR(80) NOT NULL DEFAULT 'Bengaluru',
    pincode VARCHAR(15) NOT NULL DEFAULT '560001',
    connection_type VARCHAR(20) NOT NULL DEFAULT 'RESIDENTIAL',
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_customer_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE SET NULL
);

CREATE INDEX idx_customers_code ON customers(customer_code);
CREATE INDEX idx_customers_status ON customers(status);

-- 3. METERS TABLE
CREATE TABLE meters (
    id INT PRIMARY KEY AUTO_INCREMENT,
    meter_code VARCHAR(30) NOT NULL UNIQUE,
    customer_id INT NULL,
    meter_type VARCHAR(20) NOT NULL DEFAULT 'RESIDENTIAL',
    location VARCHAR(150),
    nominal_voltage DECIMAL(8,2) NOT NULL DEFAULT 230.00,
    max_load_kw DECIMAL(8,2) NOT NULL DEFAULT 10.00,
    current_reading_kwh DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    last_voltage DECIMAL(8,2) NOT NULL DEFAULT 230.00,
    last_current DECIMAL(8,2) NOT NULL DEFAULT 0.00,
    status VARCHAR(30) NOT NULL DEFAULT 'ACTIVE',
    installed_at DATE,
    last_reading_at TIMESTAMP NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_meter_customer FOREIGN KEY (customer_id) REFERENCES customers(id) ON DELETE SET NULL
);

CREATE INDEX idx_meters_code ON meters(meter_code);
CREATE INDEX idx_meters_status ON meters(status);
CREATE INDEX idx_meters_customer ON meters(customer_id);

-- 4. METER READINGS TABLE (Simulated Hardware Measurements)
CREATE TABLE meter_readings (
    id INT PRIMARY KEY AUTO_INCREMENT,
    meter_id INT NOT NULL,
    customer_id INT NULL,
    previous_reading DECIMAL(12,2) NOT NULL,
    current_reading DECIMAL(12,2) NOT NULL,
    units_consumed DECIMAL(12,2) NOT NULL,
    supplied_energy_kwh DECIMAL(12,2) NOT NULL,
    voltage DECIMAL(8,2) NOT NULL,
    current_amp DECIMAL(8,2) NOT NULL,
    power_factor DECIMAL(4,2) NOT NULL DEFAULT 0.95,
    tamper_flag BOOLEAN NOT NULL DEFAULT FALSE,
    reading_source VARCHAR(30) NOT NULL DEFAULT 'SIMULATED_AUTO',
    recorded_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_reading_meter FOREIGN KEY (meter_id) REFERENCES meters(id) ON DELETE CASCADE,
    CONSTRAINT fk_reading_customer FOREIGN KEY (customer_id) REFERENCES customers(id) ON DELETE SET NULL
);

CREATE INDEX idx_readings_meter ON meter_readings(meter_id);
CREATE INDEX idx_readings_recorded ON meter_readings(recorded_at);

-- 5. CONSUMPTION RECORDS TABLE
CREATE TABLE consumption_records (
    id INT PRIMARY KEY AUTO_INCREMENT,
    customer_id INT NOT NULL,
    meter_id INT NOT NULL,
    record_date DATE NOT NULL,
    billing_month VARCHAR(7) NOT NULL,
    units_kwh DECIMAL(12,2) NOT NULL,
    peak_hour INT NOT NULL DEFAULT 19,
    peak_load_kw DECIMAL(8,2) NOT NULL DEFAULT 2.50,
    efficiency_score INT NOT NULL DEFAULT 85,
    is_simulated BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_cons_customer FOREIGN KEY (customer_id) REFERENCES customers(id) ON DELETE CASCADE,
    CONSTRAINT fk_cons_meter FOREIGN KEY (meter_id) REFERENCES meters(id) ON DELETE CASCADE
);

CREATE INDEX idx_cons_month ON consumption_records(billing_month);
CREATE INDEX idx_cons_date ON consumption_records(record_date);
CREATE INDEX idx_cons_customer ON consumption_records(customer_id);

-- 6. TARIFFS TABLE (Configurable Demonstration Tariffs - NOT official BESCOM rates)
CREATE TABLE tariffs (
    id INT PRIMARY KEY AUTO_INCREMENT,
    tariff_name VARCHAR(80) NOT NULL,
    connection_type VARCHAR(20) NOT NULL UNIQUE,
    rate_per_kwh DECIMAL(8,2) NOT NULL,
    fixed_charge DECIMAL(8,2) NOT NULL,
    additional_charge DECIMAL(8,2) NOT NULL DEFAULT 0.00,
    tax_percent DECIMAL(5,2) NOT NULL DEFAULT 5.00,
    tolerance_percent DECIMAL(5,2) NOT NULL DEFAULT 15.00,
    drop_threshold_percent DECIMAL(5,2) NOT NULL DEFAULT 45.00,
    spike_multiplier DECIMAL(5,2) NOT NULL DEFAULT 2.50,
    is_demo_tariff BOOLEAN NOT NULL DEFAULT TRUE,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
);

-- 7. ELECTRICITY BILLS TABLE
CREATE TABLE electricity_bills (
    id INT PRIMARY KEY AUTO_INCREMENT,
    bill_number VARCHAR(40) NOT NULL UNIQUE,
    customer_id INT NOT NULL,
    meter_id INT NOT NULL,
    billing_month VARCHAR(7) NOT NULL,
    units_consumed DECIMAL(12,2) NOT NULL,
    rate_per_kwh DECIMAL(8,2) NOT NULL,
    energy_charge DECIMAL(12,2) NOT NULL,
    fixed_charge DECIMAL(12,2) NOT NULL,
    additional_charge DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    tax_amount DECIMAL(12,2) NOT NULL,
    total_amount DECIMAL(12,2) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'UNPAID',
    due_date DATE NOT NULL,
    generated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    paid_at TIMESTAMP NULL,
    CONSTRAINT fk_bill_customer FOREIGN KEY (customer_id) REFERENCES customers(id) ON DELETE CASCADE,
    CONSTRAINT fk_bill_meter FOREIGN KEY (meter_id) REFERENCES meters(id) ON DELETE CASCADE
);

CREATE INDEX idx_bills_month ON electricity_bills(billing_month);
CREATE INDEX idx_bills_status ON electricity_bills(status);
CREATE INDEX idx_bills_customer ON electricity_bills(customer_id);

-- 8. PAYMENTS TABLE
CREATE TABLE payments (
    id INT PRIMARY KEY AUTO_INCREMENT,
    bill_id INT NOT NULL,
    customer_id INT NOT NULL,
    receipt_number VARCHAR(40) NOT NULL UNIQUE,
    amount DECIMAL(12,2) NOT NULL,
    payment_method VARCHAR(30) NOT NULL,
    transaction_ref VARCHAR(60) NOT NULL,
    payment_status VARCHAR(20) NOT NULL DEFAULT 'SUCCESS',
    paid_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_payment_bill FOREIGN KEY (bill_id) REFERENCES electricity_bills(id) ON DELETE CASCADE,
    CONSTRAINT fk_payment_customer FOREIGN KEY (customer_id) REFERENCES customers(id) ON DELETE CASCADE
);

CREATE INDEX idx_payments_customer ON payments(customer_id);

-- 9. THEFT ALERTS TABLE
CREATE TABLE theft_alerts (
    id INT PRIMARY KEY AUTO_INCREMENT,
    meter_id INT NOT NULL,
    customer_id INT NULL,
    reading_id INT NULL,
    detection_type VARCHAR(80) NOT NULL,
    previous_reading DECIMAL(12,2) NOT NULL,
    current_reading DECIMAL(12,2) NOT NULL,
    difference_kwh DECIMAL(12,2) NOT NULL,
    variance_percent DECIMAL(6,2) NOT NULL DEFAULT 0.00,
    severity VARCHAR(20) NOT NULL DEFAULT 'MEDIUM',
    investigation_status VARCHAR(30) NOT NULL DEFAULT 'Suspicious',
    description TEXT NOT NULL,
    admin_remarks TEXT NULL,
    detected_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_alert_meter FOREIGN KEY (meter_id) REFERENCES meters(id) ON DELETE CASCADE,
    CONSTRAINT fk_alert_customer FOREIGN KEY (customer_id) REFERENCES customers(id) ON DELETE SET NULL,
    CONSTRAINT fk_alert_reading FOREIGN KEY (reading_id) REFERENCES meter_readings(id) ON DELETE SET NULL
);

CREATE INDEX idx_alerts_status ON theft_alerts(investigation_status);
CREATE INDEX idx_alerts_severity ON theft_alerts(severity);
CREATE INDEX idx_alerts_detected ON theft_alerts(detected_at);

-- 10. NOTIFICATIONS TABLE
CREATE TABLE notifications (
    id INT PRIMARY KEY AUTO_INCREMENT,
    user_id INT NULL,
    target_role VARCHAR(20) NOT NULL DEFAULT 'ALL',
    category VARCHAR(30) NOT NULL,
    title VARCHAR(140) NOT NULL,
    message TEXT NOT NULL,
    severity VARCHAR(20) NOT NULL DEFAULT 'INFO',
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_notif_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE INDEX idx_notif_user ON notifications(user_id);
CREATE INDEX idx_notif_read ON notifications(is_read);

-- 11. ADMIN ACTIVITY LOGS TABLE
CREATE TABLE admin_activity_logs (
    id INT PRIMARY KEY AUTO_INCREMENT,
    admin_user_id INT NULL,
    admin_name VARCHAR(120) NOT NULL,
    action_type VARCHAR(60) NOT NULL,
    target_entity VARCHAR(60),
    details TEXT NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_log_admin FOREIGN KEY (admin_user_id) REFERENCES users(id) ON DELETE SET NULL
);

CREATE INDEX idx_logs_created ON admin_activity_logs(created_at);

-- ============================================================================
-- SAMPLE DEMONSTRATION DATA
-- Passwords (BCrypt):
--   Admin:    admin@powergrid.io    / admin123
--   Customer: aarav@powergrid.io    / customer123
--             priya@powergrid.io    / customer123
--             rohan@powergrid.io    / customer123
--             sneha@powergrid.io    / customer123
--             vikram@powergrid.io   / customer123
-- ============================================================================

INSERT INTO users (username, email, password_hash, full_name, role, status) VALUES
('admin', 'admin@powergrid.io', '$2a$10$YBpjdKQFnG83Ows3eJJ6e.efi5NWvVBAYSvl152o6XClF9NYpWmqu', 'Dr. Arjun Verma (Grid Admin)', 'ADMIN', 'ACTIVE'),
('aarav.sharma', 'aarav@powergrid.io', '$2a$10$ElyKgA2IP1otXQ3ZgtY9CuRXaDRGTfRaQF3VyIQceqF2NfMows8pe', 'Aarav Sharma', 'CUSTOMER', 'ACTIVE'),
('priya.nair', 'priya@powergrid.io', '$2a$10$ElyKgA2IP1otXQ3ZgtY9CuRXaDRGTfRaQF3VyIQceqF2NfMows8pe', 'Priya Nair', 'CUSTOMER', 'ACTIVE'),
('rohan.mehta', 'rohan@powergrid.io', '$2a$10$ElyKgA2IP1otXQ3ZgtY9CuRXaDRGTfRaQF3VyIQceqF2NfMows8pe', 'Rohan Mehta (Apex Retail)', 'CUSTOMER', 'ACTIVE'),
('sneha.iyer', 'sneha@powergrid.io', '$2a$10$ElyKgA2IP1otXQ3ZgtY9CuRXaDRGTfRaQF3VyIQceqF2NfMows8pe', 'Sneha Iyer', 'CUSTOMER', 'ACTIVE'),
('vikram.rao', 'vikram@powergrid.io', '$2a$10$ElyKgA2IP1otXQ3ZgtY9CuRXaDRGTfRaQF3VyIQceqF2NfMows8pe', 'Vikram Rao (Orion Fab)', 'CUSTOMER', 'ACTIVE');

INSERT INTO customers (user_id, customer_code, full_name, email, phone, address, city, pincode, connection_type, status) VALUES
(2, 'CUST-1001', 'Aarav Sharma', 'aarav@powergrid.io', '+91-9845011223', '42 Indiranagar 100ft Rd', 'Bengaluru', '560038', 'RESIDENTIAL', 'ACTIVE'),
(3, 'CUST-1002', 'Priya Nair', 'priya@powergrid.io', '+91-9845022334', '18 Koramangala 4th Block', 'Bengaluru', '560034', 'RESIDENTIAL', 'ACTIVE'),
(4, 'CUST-1003', 'Rohan Mehta (Apex Retail)', 'rohan@powergrid.io', '+91-9845033445', '77 MG Road Commercial Plaza', 'Bengaluru', '560001', 'COMMERCIAL', 'ACTIVE'),
(5, 'CUST-1004', 'Sneha Iyer', 'sneha@powergrid.io', '+91-9845044556', '9 Jayanagar 3rd Block', 'Bengaluru', '560011', 'RESIDENTIAL', 'ACTIVE'),
(6, 'CUST-1005', 'Vikram Rao (Orion Fab)', 'vikram@powergrid.io', '+91-9845055667', 'Plot 14 Peenya Industrial Area', 'Bengaluru', '560058', 'INDUSTRIAL', 'ACTIVE');

INSERT INTO meters (meter_code, customer_id, meter_type, location, nominal_voltage, max_load_kw, current_reading_kwh, last_voltage, last_current, status, installed_at, last_reading_at) VALUES
('MTR-1001', 1, 'RESIDENTIAL', 'Indiranagar Feeder A-12', 230.00, 8.00, 1420.50, 231.40, 6.20, 'ACTIVE', '2025-04-10', NOW()),
('MTR-1002', 2, 'RESIDENTIAL', 'Koramangala Feeder B-04', 230.00, 8.00, 985.20, 228.90, 4.10, 'SUSPICIOUS', '2025-05-15', NOW()),
('MTR-1003', 3, 'COMMERCIAL', 'MG Road Sub-Station C-09', 230.00, 25.00, 4890.00, 232.10, 18.40, 'ACTIVE', '2025-02-20', NOW()),
('MTR-1004', 4, 'RESIDENTIAL', 'Jayanagar Feeder D-02', 230.00, 6.00, 610.00, 0.00, 0.00, 'DISCONNECTED', '2025-06-01', DATE_SUB(NOW(), INTERVAL 3 DAY)),
('MTR-1005', 5, 'INDUSTRIAL', 'Peenya HT Line E-19', 415.00, 75.00, 18450.00, 413.50, 44.80, 'SUSPICIOUS', '2025-01-12', NOW()),
('MTR-1006', NULL, 'RESIDENTIAL', 'Spare Pool Warehouse', 230.00, 8.00, 0.00, 230.00, 0.00, 'INACTIVE', '2026-01-01', NULL);

INSERT INTO tariffs (tariff_name, connection_type, rate_per_kwh, fixed_charge, additional_charge, tax_percent, tolerance_percent, drop_threshold_percent, spike_multiplier, is_demo_tariff) VALUES
('Demo Residential Smart Tariff', 'RESIDENTIAL', 6.50, 120.00, 35.00, 5.00, 15.00, 45.00, 2.50, TRUE),
('Demo Commercial Smart Tariff', 'COMMERCIAL', 8.75, 350.00, 95.00, 8.00, 12.00, 40.00, 2.30, TRUE),
('Demo Industrial Smart Tariff', 'INDUSTRIAL', 10.25, 850.00, 240.00, 10.00, 10.00, 35.00, 2.10, TRUE);

INSERT INTO meter_readings (meter_id, customer_id, previous_reading, current_reading, units_consumed, supplied_energy_kwh, voltage, current_amp, power_factor, tamper_flag, reading_source, recorded_at) VALUES
(1, 1, 1398.00, 1420.50, 22.50, 23.10, 231.40, 6.20, 0.96, FALSE, 'SIMULATED_AUTO', DATE_SUB(NOW(), INTERVAL 2 HOUR)),
(2, 2, 976.00, 985.20, 9.20, 28.50, 219.20, 1.90, 0.84, TRUE, 'SIMULATED_AUTO', DATE_SUB(NOW(), INTERVAL 1 HOUR)),
(3, 3, 4815.00, 4890.00, 75.00, 77.20, 232.10, 18.40, 0.97, FALSE, 'SIMULATED_AUTO', DATE_SUB(NOW(), INTERVAL 3 HOUR)),
(4, 4, 610.00, 610.00, 0.00, 14.00, 0.00, 0.00, 0.00, FALSE, 'SIMULATED_AUTO', DATE_SUB(NOW(), INTERVAL 1 DAY)),
(5, 5, 18385.00, 18450.00, 65.00, 100.00, 398.40, 16.80, 0.81, TRUE, 'TAMPER_TEST', DATE_SUB(NOW(), INTERVAL 30 MINUTE));

INSERT INTO consumption_records (customer_id, meter_id, record_date, billing_month, units_kwh, peak_hour, peak_load_kw, efficiency_score, is_simulated) VALUES
(1, 1, DATE_SUB(CURDATE(), INTERVAL 6 DAY), DATE_FORMAT(CURDATE(), '%Y-%m'), 18.40, 19, 3.20, 91, TRUE),
(1, 1, DATE_SUB(CURDATE(), INTERVAL 5 DAY), DATE_FORMAT(CURDATE(), '%Y-%m'), 21.10, 20, 3.60, 89, TRUE),
(1, 1, DATE_SUB(CURDATE(), INTERVAL 4 DAY), DATE_FORMAT(CURDATE(), '%Y-%m'), 19.70, 19, 3.10, 90, TRUE),
(1, 1, DATE_SUB(CURDATE(), INTERVAL 3 DAY), DATE_FORMAT(CURDATE(), '%Y-%m'), 24.30, 21, 4.10, 84, TRUE),
(1, 1, DATE_SUB(CURDATE(), INTERVAL 2 DAY), DATE_FORMAT(CURDATE(), '%Y-%m'), 20.80, 19, 3.40, 88, TRUE),
(1, 1, DATE_SUB(CURDATE(), INTERVAL 1 DAY), DATE_FORMAT(CURDATE(), '%Y-%m'), 22.50, 20, 3.80, 87, TRUE),
(2, 2, DATE_SUB(CURDATE(), INTERVAL 3 DAY), DATE_FORMAT(CURDATE(), '%Y-%m'), 27.00, 20, 4.40, 78, TRUE),
(2, 2, DATE_SUB(CURDATE(), INTERVAL 2 DAY), DATE_FORMAT(CURDATE(), '%Y-%m'), 25.40, 19, 4.10, 79, TRUE),
(2, 2, DATE_SUB(CURDATE(), INTERVAL 1 DAY), DATE_FORMAT(CURDATE(), '%Y-%m'), 9.20, 22, 1.40, 56, TRUE),
(3, 3, DATE_SUB(CURDATE(), INTERVAL 2 DAY), DATE_FORMAT(CURDATE(), '%Y-%m'), 72.50, 15, 11.80, 86, TRUE),
(3, 3, DATE_SUB(CURDATE(), INTERVAL 1 DAY), DATE_FORMAT(CURDATE(), '%Y-%m'), 75.00, 16, 12.10, 85, TRUE),
(5, 5, DATE_SUB(CURDATE(), INTERVAL 2 DAY), DATE_FORMAT(CURDATE(), '%Y-%m'), 192.00, 14, 34.50, 74, TRUE),
(5, 5, DATE_SUB(CURDATE(), INTERVAL 1 DAY), DATE_FORMAT(CURDATE(), '%Y-%m'), 65.00, 14, 15.20, 48, TRUE),
(1, 1, DATE_SUB(CURDATE(), INTERVAL 32 DAY), DATE_FORMAT(DATE_SUB(CURDATE(), INTERVAL 1 MONTH), '%Y-%m'), 345.00, 20, 4.20, 88, TRUE),
(2, 2, DATE_SUB(CURDATE(), INTERVAL 32 DAY), DATE_FORMAT(DATE_SUB(CURDATE(), INTERVAL 1 MONTH), '%Y-%m'), 410.00, 21, 4.80, 80, TRUE),
(3, 3, DATE_SUB(CURDATE(), INTERVAL 32 DAY), DATE_FORMAT(DATE_SUB(CURDATE(), INTERVAL 1 MONTH), '%Y-%m'), 1820.00, 15, 13.40, 84, TRUE),
(5, 5, DATE_SUB(CURDATE(), INTERVAL 32 DAY), DATE_FORMAT(DATE_SUB(CURDATE(), INTERVAL 1 MONTH), '%Y-%m'), 4250.00, 14, 38.00, 76, TRUE);

INSERT INTO electricity_bills (bill_number, customer_id, meter_id, billing_month, units_consumed, rate_per_kwh, energy_charge, fixed_charge, additional_charge, tax_amount, total_amount, status, due_date, paid_at) VALUES
('BILL-202611-1001', 1, 1, DATE_FORMAT(DATE_SUB(CURDATE(), INTERVAL 1 MONTH), '%Y-%m'), 345.00, 6.50, 2242.50, 120.00, 35.00, 119.88, 2517.38, 'PAID', DATE_SUB(CURDATE(), INTERVAL 10 DAY), DATE_SUB(CURDATE(), INTERVAL 12 DAY)),
('BILL-202611-1002', 2, 2, DATE_FORMAT(DATE_SUB(CURDATE(), INTERVAL 1 MONTH), '%Y-%m'), 410.00, 6.50, 2665.00, 120.00, 35.00, 141.00, 2961.00, 'UNPAID', DATE_ADD(CURDATE(), INTERVAL 5 DAY), NULL),
('BILL-202611-1003', 3, 3, DATE_FORMAT(DATE_SUB(CURDATE(), INTERVAL 1 MONTH), '%Y-%m'), 1820.00, 8.75, 15925.00, 350.00, 95.00, 1309.60, 17679.60, 'PAID', DATE_SUB(CURDATE(), INTERVAL 8 DAY), DATE_SUB(CURDATE(), INTERVAL 9 DAY)),
('BILL-202611-1005', 5, 5, DATE_FORMAT(DATE_SUB(CURDATE(), INTERVAL 1 MONTH), '%Y-%m'), 4250.00, 10.25, 43562.50, 850.00, 240.00, 4465.25, 49117.75, 'UNPAID', DATE_ADD(CURDATE(), INTERVAL 4 DAY), NULL);

INSERT INTO payments (bill_id, customer_id, receipt_number, amount, payment_method, transaction_ref, payment_status, paid_at) VALUES
(1, 1, 'RCPT-900101', 2517.38, 'UPI', 'TXN-UPI-7748291', 'SUCCESS', DATE_SUB(NOW(), INTERVAL 12 DAY)),
(3, 3, 'RCPT-900102', 17679.60, 'NET_BANKING', 'TXN-NB-9920144', 'SUCCESS', DATE_SUB(NOW(), INTERVAL 9 DAY));

INSERT INTO theft_alerts (meter_id, customer_id, reading_id, detection_type, previous_reading, current_reading, difference_kwh, variance_percent, severity, investigation_status, description, admin_remarks) VALUES
(5, 5, 5, 'Supplied vs Recorded Mismatch', 18385.00, 18450.00, 35.00, 35.00, 'CRITICAL', 'Under Investigation', 'Simulated distribution input was 100.00 kWh while recorded meter consumption was 65.00 kWh (35.0% loss, exceeding 10.0% industrial tolerance).', 'Field inspection team scheduled for Peenya HT Line E-19.'),
(2, 2, 2, 'Sudden Abnormal Consumption Drop', 976.00, 985.20, 19.30, 67.72, 'HIGH', 'Suspicious', 'Recorded consumption dropped sharply to 9.20 kWh against 26.20 kWh historical baseline and 28.50 kWh supplied energy; tamper seal bit flagged.', 'Awaiting automated re-poll verification.'),
(4, 4, 4, 'Suspicious Zero-Consumption Pattern', 610.00, 610.00, 14.00, 100.00, 'MEDIUM', 'Confirmed', 'Zero recorded units while feeder reported 14.00 kWh downstream draw; meter bypass confirmed during audit.', 'Meter disconnected pending compliance regularization.');

INSERT INTO notifications (user_id, target_role, category, title, message, severity, is_read) VALUES
(1, 'ADMIN', 'THEFT', 'Critical Energy Mismatch on MTR-1005', 'Distribution input 100 kWh vs recorded 65 kWh (35% variance) detected on Orion Fab.', 'CRITICAL', FALSE),
(1, 'ADMIN', 'ABNORMAL_READING', 'Tamper & Drop Flag on MTR-1002', 'Priya Nair smart meter recorded sudden 67.7% consumption drop with tamper bit active.', 'WARNING', FALSE),
(3, 'CUSTOMER', 'UNPAID_BILL', 'Monthly Electricity Bill Due', 'Your electricity bill BILL-202611-1002 for Rs. 2,961.00 is unpaid. Please clear before due date.', 'WARNING', FALSE),
(3, 'CUSTOMER', 'ABNORMAL_READING', 'Abnormal Meter Activity Alert', 'An unusual consumption drop was flagged on MTR-1002 for verification.', 'WARNING', FALSE),
(2, 'CUSTOMER', 'SYSTEM', 'Smart Meter Online & Verified', 'Your residential smart meter MTR-1001 is operating within optimal efficiency (89/100).', 'INFO', TRUE);

INSERT INTO admin_activity_logs (admin_user_id, admin_name, action_type, target_entity, details) VALUES
(1, 'Dr. Arjun Verma (Grid Admin)', 'SYSTEM_INIT', 'Database', 'Initialized Intelligent Power Consumption & Theft Detection System sample dataset.'),
(1, 'Dr. Arjun Verma (Grid Admin)', 'THEFT_REVIEW', 'MTR-1005', 'Escalated Supplied vs Recorded Mismatch alert on MTR-1005 to Under Investigation.'),
(1, 'Dr. Arjun Verma (Grid Admin)', 'METER_DISCONNECT', 'MTR-1004', 'Marked MTR-1004 as DISCONNECTED following confirmed bypass audit.');
