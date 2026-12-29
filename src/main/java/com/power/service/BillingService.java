package com.power.service;

import com.power.dao.BillDAO;
import com.power.dao.ConsumptionDAO;
import com.power.dao.CustomerDAO;
import com.power.dao.MeterDAO;
import com.power.dao.NotificationDAO;
import com.power.dao.TariffDAO;
import com.power.model.AbstractSmartMeter;
import com.power.model.Customer;
import com.power.model.ElectricityBill;
import com.power.model.Meter;
import com.power.model.MeterFactory;
import com.power.model.Notification;
import com.power.model.Payment;
import com.power.model.Tariff;

import java.sql.Date;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Electricity Billing, Demonstration Tariff Calculation, and Energy Analytics Service.
 */
public class BillingService {

    private final BillDAO billDAO = new BillDAO();
    private final CustomerDAO customerDAO = new CustomerDAO();
    private final MeterDAO meterDAO = new MeterDAO();
    private final TariffDAO tariffDAO = new TariffDAO();
    private final ConsumptionDAO consumptionDAO = new ConsumptionDAO();
    private final NotificationDAO notificationDAO = new NotificationDAO();

    public ElectricityBill generateBillForCustomer(int customerId, String billingMonth) throws SQLException {
        String month = (billingMonth == null || billingMonth.trim().isEmpty())
                ? LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM"))
                : billingMonth.trim();

        Customer customer = customerDAO.findById(customerId);
        if (customer == null) {
            throw new IllegalArgumentException("Customer not found.");
        }
        Meter meter = meterDAO.findByCustomerId(customerId);
        if (meter == null) {
            throw new IllegalArgumentException("Customer " + customer.getFullName() + " has no assigned smart meter.");
        }
        if (billDAO.existsForCustomerMonth(customerId, month)) {
            throw new IllegalStateException("Bill already exists for " + customer.getFullName() + " for " + month);
        }

        double units = consumptionDAO.getCustomerUnitsForMonth(customerId, month);
        if (units <= 0.0) {
            Tariff t = tariffDAO.findByConnectionType(customer.getConnectionType());
            AbstractSmartMeter smart = MeterFactory.create(meter, t);
            units = round2(smart.getTypicalIntervalUnits() * 15.0);
        }

        Tariff tariff = tariffDAO.findByConnectionType(customer.getConnectionType());
        AbstractSmartMeter smart = MeterFactory.create(meter, tariff);

        double energyCharge = smart.calculateEnergyCharge(units);
        double fixedCharge = smart.getFixedCharge();
        double additionalCharge = smart.getAdditionalCharge();
        double subTotal = energyCharge + fixedCharge + additionalCharge;
        double taxAmount = round2(subTotal * (smart.getTaxPercent() / 100.0));
        double totalAmount = round2(subTotal + taxAmount);

        ElectricityBill bill = new ElectricityBill();
        bill.setBillNumber("BILL-" + month.replace("-", "") + "-" + (1000 + customerId));
        bill.setCustomerId(customerId);
        bill.setMeterId(meter.getId());
        bill.setBillingMonth(month);
        bill.setUnitsConsumed(round2(units));
        bill.setRatePerKwh(smart.getTariffRate());
        bill.setEnergyCharge(energyCharge);
        bill.setFixedCharge(fixedCharge);
        bill.setAdditionalCharge(additionalCharge);
        bill.setTaxAmount(taxAmount);
        bill.setTotalAmount(totalAmount);
        bill.setStatus("UNPAID");
        bill.setDueDate(Date.valueOf(LocalDate.now().plusDays(14)));

        int billId = billDAO.createBill(bill);
        bill.setId(billId);

        if (customer.getUserId() != null) {
            Notification n = new Notification();
            n.setUserId(customer.getUserId());
            n.setTargetRole("CUSTOMER");
            n.setCategory("UNPAID_BILL");
            n.setTitle("New Electricity Bill Generated (" + month + ")");
            n.setMessage("Bill " + bill.getBillNumber() + " for Rs. " + totalAmount + " (" + units + " kWh) is due on " + bill.getDueDate() + ".");
            n.setSeverity("WARNING");
            n.setRead(false);
            notificationDAO.insert(n);
        }
        return billDAO.findById(billId);
    }

    public List<ElectricityBill> generateMonthlyBillsForAll(String billingMonth) throws SQLException {
        String month = (billingMonth == null || billingMonth.trim().isEmpty())
                ? LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM"))
                : billingMonth.trim();
        List<Customer> customers = customerDAO.findAll(null);
        List<ElectricityBill> created = new ArrayList<>();
        for (Customer c : customers) {
            if (!"ACTIVE".equalsIgnoreCase(c.getStatus())) continue;
            if (billDAO.existsForCustomerMonth(c.getId(), month)) continue;
            if (meterDAO.findByCustomerId(c.getId()) == null) continue;
            created.add(generateBillForCustomer(c.getId(), month));
        }
        return created;
    }

    public Payment payBill(int billId, Integer requestingCustomerId, String paymentMethod) throws SQLException {
        ElectricityBill bill = billDAO.findById(billId);
        if (bill == null) {
            throw new IllegalArgumentException("Bill not found.");
        }
        if (requestingCustomerId != null && bill.getCustomerId() != requestingCustomerId) {
            throw new SecurityException("Unauthorized access to another customer's bill.");
        }
        if ("PAID".equalsIgnoreCase(bill.getStatus())) {
            throw new IllegalStateException("Bill is already paid.");
        }
        String method = (paymentMethod == null || paymentMethod.trim().isEmpty()) ? "UPI" : paymentMethod.trim().toUpperCase();
        return billDAO.markPaid(bill.getId(), bill.getCustomerId(), bill.getTotalAmount(), method);
    }

    public Map<String, Object> estimateCustomerInsights(Customer customer, Meter meter) throws SQLException {
        Map<String, Object> insights = new LinkedHashMap<>();
        LocalDate now = LocalDate.now();
        String curMonth = now.format(DateTimeFormatter.ofPattern("yyyy-MM"));
        String prevMonth = now.minusMonths(1).format(DateTimeFormatter.ofPattern("yyyy-MM"));

        double curUnits = consumptionDAO.getCustomerUnitsForMonth(customer.getId(), curMonth);
        double prevUnits = consumptionDAO.getCustomerUnitsForMonth(customer.getId(), prevMonth);

        Tariff tariff = tariffDAO.findByConnectionType(customer.getConnectionType());
        AbstractSmartMeter smart = meter != null ? MeterFactory.create(meter, tariff) : null;
        double estimatedBill = smart != null ? smart.calculateTotalBill(curUnits) : 0.0;

        List<Map<String, Object>> daily = consumptionDAO.getCustomerDailyRecords(customer.getId(), 30);
        int avgEfficiency = 85;
        int peakHour = 19;
        if (!daily.isEmpty()) {
            int sumEff = 0;
            Map<Integer, Integer> hourFreq = new HashMap<>();
            for (Map<String, Object> row : daily) {
                sumEff += ((Number) row.get("efficiencyScore")).intValue();
                int hr = ((Number) row.get("peakHour")).intValue();
                hourFreq.put(hr, hourFreq.getOrDefault(hr, 0) + 1);
            }
            avgEfficiency = Math.round((float) sumEff / daily.size());
            peakHour = hourFreq.entrySet().stream()
                    .max(Map.Entry.comparingByValue())
                    .map(Map.Entry::getKey).orElse(19);
        }

        double projectedNextMonth = prevUnits > 0
                ? round2((curUnits * 0.6) + (prevUnits * 0.4) + 15.0)
                : round2(curUnits * 1.12);

        List<String> recommendations = new ArrayList<>();
        recommendations.add("Peak demand typically occurs around " + peakHour + ":00 hrs. Shifting heavy appliances by 2 hours can reduce peak load stress.");
        if (avgEfficiency < 80) {
            recommendations.add("Estimated efficiency score is " + avgEfficiency + "/100. Inspect HVAC/motor loads and standby power draw.");
        } else {
            recommendations.add("Strong efficiency score (" + avgEfficiency + "/100). Maintain off-peak scheduling to keep bills predictable.");
        }
        if (meter != null && "SUSPICIOUS".equalsIgnoreCase(meter.getStatus())) {
            recommendations.add("Meter is flagged SUSPICIOUS by rule-based diagnostics. Avoid tampering and request grid inspection if readings look inaccurate.");
        }

        insights.put("currentMonthUnits", round2(curUnits));
        insights.put("previousMonthUnits", round2(prevUnits));
        insights.put("estimatedBillAmount", estimatedBill);
        insights.put("projectedNextMonthUnits", projectedNextMonth);
        insights.put("peakHour", peakHour);
        insights.put("efficiencyScore", avgEfficiency);
        insights.put("recommendations", recommendations);
        insights.put("isEstimate", true);
        return insights;
    }

    private double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
