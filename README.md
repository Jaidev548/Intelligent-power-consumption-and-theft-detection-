# Intelligent Power Consumption & Theft Detection System

A full-stack **Java Servlet + JDBC + MySQL + Glassmorphism HTML5/CSS3/JS** academic web application simulating smart electricity metering, billing, analytics, and rule-based electricity theft detection without physical hardware.

## Technology Stack
- **Frontend:** HTML5, CSS3 (Glassmorphism + Light/Dark Theme), Vanilla ES6 JavaScript, Chart.js, Font Awesome
- **Backend:** Java 11+, Java Servlets (`javax.servlet-api`), JDBC, Jackson JSON, BCrypt (`jbcrypt`)
- **Database:** MySQL 8 (`intelligent_power_system`) with automatic embedded H2 (MySQL mode) fallback
- **Server & Build:** Apache Maven (`war`), Apache Tomcat 9

## Java OOP Architecture
- **Abstraction:** `Billable` & `TheftDetectable` interfaces, `AbstractSmartMeter` abstract class, `TheftDetectionService.DetectionRule` strategy interface
- **Inheritance & Polymorphism:** `ResidentialMeter`, `CommercialMeter`, and `IndustrialMeter` created via `MeterFactory`
- **Encapsulation:** Validated domain models in `com.power.model` and strict server-side RBAC in `AuthFilter`

## Database Setup (MySQL 8)
1. Import `database/database.sql` into MySQL 8:
   ```sql
   SOURCE database/database.sql;
   ```
2. Copy `src/main/resources/db.properties.example` to `src/main/resources/db.properties` and update it with your MySQL `root` password.
   *(If MySQL is unreachable, `DBConnection` automatically falls back to an embedded H2 database in MySQL mode with identical schema and sample data.)*

## Demo Login Accounts
- **Admin:** `admin@powergrid.io` / `admin123`
- **Customer:** `aarav@powergrid.io` / `customer123`

## Build & Run on Apache Tomcat
```powershell
mvn clean package
```
Deploy `target/intelligent-power-system.war` to Tomcat `webapps/` and visit:
`http://localhost:8080/intelligent-power-system/`
