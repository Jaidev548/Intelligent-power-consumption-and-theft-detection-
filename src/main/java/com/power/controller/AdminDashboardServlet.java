package com.power.controller;

import com.power.dao.*;
import com.power.util.DBConnection;
import com.power.util.JsonUtil;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.*;
import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

@WebServlet("/api/admin/dashboard")
public class AdminDashboardServlet extends HttpServlet {

    private final CustomerDAO customerDAO = new CustomerDAO();
    private final MeterDAO meterDAO = new MeterDAO();
    private final ConsumptionDAO consumptionDAO = new ConsumptionDAO();
    private final BillDAO billDAO = new BillDAO();
    private final TheftAlertDAO theftAlertDAO = new TheftAlertDAO();
    private final ActivityLogDAO activityLogDAO = new ActivityLogDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        try {
            String currentMonth = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM"));
            Map<String, Object> billStats = billDAO.getSummaryStats();

            double totalUnitsAll = consumptionDAO.getTotalUnitsAllTime();
            double monthlyUnits = consumptionDAO.getTotalUnitsForMonth(currentMonth);

            Map<String, Object> kpis = new LinkedHashMap<>();
            kpis.put("totalCustomers", customerDAO.countAll());
            kpis.put("totalConsumptionKwh", Math.round(totalUnitsAll * 100.0) / 100.0);
            kpis.put("monthlyUnitsKwh", Math.round(monthlyUnits * 100.0) / 100.0);
            kpis.put("totalBills", billStats.getOrDefault("totalBills", 0));
            kpis.put("activeMeters", meterDAO.countByStatus("ACTIVE"));
            kpis.put("suspiciousMeters", meterDAO.countByStatus("SUSPICIOUS"));
            kpis.put("confirmedTheftCases", theftAlertDAO.countByStatus("Confirmed"));
            kpis.put("totalRevenue", billStats.getOrDefault("totalRevenue", 0.0));
            kpis.put("pendingAmount", billStats.getOrDefault("pendingAmount", 0.0));

            List<Map<String, Object>> dailySeries = consumptionDAO.getDailySeries(null, 7);
            List<Map<String, Object>> weeklySeries = buildWeeklySeries(consumptionDAO.getDailySeries(null, 28));
            List<Map<String, Object>> monthlySeries = consumptionDAO.getMonthlySeries(null, 6);

            // Simple rule-based prediction for next month (clearly flagged as estimate)
            double predictedNextMonth = monthlyUnits > 0
                    ? Math.round((monthlyUnits * 1.08) * 100.0) / 100.0
                    : 6500.0;

            Map<String, Object> data = new LinkedHashMap<>();
            data.put("kpis", kpis);
            data.put("dailyChart", dailySeries);
            data.put("weeklyChart", weeklySeries);
            data.put("monthlyChart", monthlySeries);
            data.put("customerComparison", consumptionDAO.getCustomerComparison());
            data.put("theftStats", theftAlertDAO.getBreakdownByStatus());
            data.put("recentAlerts", theftAlertDAO.findAll("ALL"));
            data.put("recentActivities", activityLogDAO.findRecent(10));
            data.put("predictedNextMonthKwh", predictedNextMonth);
            data.put("databaseMode", DBConnection.getActiveDatabaseMode());

            JsonUtil.sendSuccess(resp, "Admin dashboard loaded", data);
        } catch (Exception e) {
            e.printStackTrace();
            JsonUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Failed to load dashboard: " + e.getMessage());
        }
    }

    private List<Map<String, Object>> buildWeeklySeries(List<Map<String, Object>> days28) {
        List<Map<String, Object>> weeks = new ArrayList<>();
        for (int w = 0; w < 4; w++) {
            double sum = 0.0;
            for (int d = w * 7; d < (w + 1) * 7 && d < days28.size(); d++) {
                sum += ((Number) days28.get(d).get("units")).doubleValue();
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("label", "Week " + (w + 1));
            item.put("units", Math.round(sum * 100.0) / 100.0);
            weeks.add(item);
        }
        return weeks;
    }
}
