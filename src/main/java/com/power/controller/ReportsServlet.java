package com.power.controller;

import com.power.dao.BillDAO;
import com.power.dao.ConsumptionDAO;
import com.power.dao.TheftAlertDAO;
import com.power.model.ElectricityBill;
import com.power.model.TheftAlert;
import com.power.util.JsonUtil;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.*;
import java.io.IOException;
import java.io.PrintWriter;
import java.util.*;

@WebServlet("/api/admin/reports")
public class ReportsServlet extends HttpServlet {

    private final ConsumptionDAO consumptionDAO = new ConsumptionDAO();
    private final BillDAO billDAO = new BillDAO();
    private final TheftAlertDAO alertDAO = new TheftAlertDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        try {
            String format = req.getParameter("format");
            String type = req.getParameter("type");

            if ("csv".equalsIgnoreCase(format)) {
                exportCsv(resp, type == null ? "customer" : type);
                return;
            }

            List<Map<String, Object>> daily = consumptionDAO.getDailySeries(null, 14);
            List<Map<String, Object>> weekly = buildWeekly(consumptionDAO.getDailySeries(null, 28));
            List<Map<String, Object>> monthly = consumptionDAO.getMonthlySeries(null, 6);
            List<Map<String, Object>> customerWise = consumptionDAO.getCustomerComparison();
            List<Map<String, Object>> meterWise = consumptionDAO.getMeterReport();
            List<TheftAlert> theftReport = alertDAO.findAll("ALL");
            List<ElectricityBill> revenueReport = billDAO.findAll("ALL");

            Map<String, Object> data = new LinkedHashMap<>();
            data.put("daily", daily);
            data.put("weekly", weekly);
            data.put("monthly", monthly);
            data.put("customerWise", customerWise);
            data.put("meterWise", meterWise);
            data.put("theft", theftReport);
            data.put("revenue", revenueReport);
            data.put("revenueSummary", billDAO.getSummaryStats());
            JsonUtil.sendSuccess(resp, "Reports generated", data);
        } catch (Exception e) {
            e.printStackTrace();
            JsonUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, e.getMessage());
        }
    }

    private void exportCsv(HttpServletResponse resp, String type) throws Exception {
        resp.setContentType("text/csv; charset=UTF-8");
        resp.setHeader("Content-Disposition", "attachment; filename=\"power-report-" + type + ".csv\"");
        PrintWriter out = resp.getWriter();

        switch (type.toLowerCase()) {
            case "daily":
                out.println("Date,Label,Total_Units_kWh,Avg_Efficiency_Score");
                for (Map<String, Object> r : consumptionDAO.getDailySeries(null, 14)) {
                    out.printf("%s,%s,%s,%s%n", r.get("date"), r.get("label"), r.get("units"), r.get("efficiency"));
                }
                break;
            case "weekly":
                out.println("Week,Total_Units_kWh");
                for (Map<String, Object> r : buildWeekly(consumptionDAO.getDailySeries(null, 28))) {
                    out.printf("%s,%s%n", r.get("label"), r.get("units"));
                }
                break;
            case "monthly":
                out.println("Month_Code,Label,Total_Units_kWh");
                for (Map<String, Object> r : consumptionDAO.getMonthlySeries(null, 6)) {
                    out.printf("%s,%s,%s%n", r.get("month"), r.get("label"), r.get("units"));
                }
                break;
            case "meter":
                out.println("Meter_Code,Type,Status,Customer,Current_Reading_kWh,Logged_Units_kWh,Peak_Load_kW");
                for (Map<String, Object> r : consumptionDAO.getMeterReport()) {
                    out.printf("%s,%s,%s,\"%s\",%s,%s,%s%n",
                            r.get("meterCode"), r.get("meterType"), r.get("status"),
                            r.get("customerName"), r.get("currentReadingKwh"),
                            r.get("loggedUnits"), r.get("peakLoadKw"));
                }
                break;
            case "theft":
                out.println("Alert_ID,Meter_Code,Customer,Detection_Type,Diff_kWh,Variance_Pct,Severity,Status,Detected_At");
                for (TheftAlert a : alertDAO.findAll("ALL")) {
                    out.printf("%d,%s,\"%s\",\"%s\",%.2f,%.2f,%s,%s,%s%n",
                            a.getId(), a.getMeterCode(), a.getCustomerName(), a.getDetectionType(),
                            a.getDifferenceKwh(), a.getVariancePercent(), a.getSeverity(),
                            a.getInvestigationStatus(), a.getDetectedAt());
                }
                break;
            case "revenue":
                out.println("Bill_Number,Customer,Meter,Month,Units_kWh,Total_Amount_INR,Status,Due_Date");
                for (ElectricityBill b : billDAO.findAll("ALL")) {
                    out.printf("%s,\"%s\",%s,%s,%.2f,%.2f,%s,%s%n",
                            b.getBillNumber(), b.getCustomerName(), b.getMeterCode(), b.getBillingMonth(),
                            b.getUnitsConsumed(), b.getTotalAmount(), b.getStatus(), b.getDueDate());
                }
                break;
            default:
                out.println("Customer_Code,Customer_Name,Connection_Type,Total_Units_kWh,Avg_Efficiency");
                for (Map<String, Object> r : consumptionDAO.getCustomerComparison()) {
                    out.printf("%s,\"%s\",%s,%s,%s%n",
                            r.get("customerCode"), r.get("customerName"), r.get("connectionType"),
                            r.get("totalUnits"), r.get("efficiencyScore"));
                }
                break;
        }
        out.flush();
    }

    private List<Map<String, Object>> buildWeekly(List<Map<String, Object>> days28) {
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
