package com.power.service;

import com.power.dao.ConsumptionDAO;
import com.power.dao.MeterDAO;
import com.power.dao.MeterReadingDAO;
import com.power.dao.NotificationDAO;
import com.power.dao.TariffDAO;
import com.power.model.AbstractSmartMeter;
import com.power.model.ConsumptionRecord;
import com.power.model.Meter;
import com.power.model.MeterFactory;
import com.power.model.MeterReading;
import com.power.model.Notification;
import com.power.model.Tariff;
import com.power.model.TheftAlert;

import java.sql.Date;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Smart Meter Simulation Service generating realistic or fault-injected
 * simulated meter telemetry (clearly marked as simulated data).
 */
public class MeterSimulationService {

    private final MeterDAO meterDAO = new MeterDAO();
    private final MeterReadingDAO readingDAO = new MeterReadingDAO();
    private final ConsumptionDAO consumptionDAO = new ConsumptionDAO();
    private final TariffDAO tariffDAO = new TariffDAO();
    private final NotificationDAO notificationDAO = new NotificationDAO();
    private final TheftDetectionService theftDetectionService = new TheftDetectionService();
    private final Random random = new Random();

    public Map<String, Object> simulateAllActiveMeters() throws SQLException {
        List<Meter> meters = meterDAO.findAll("ALL", null);
        List<MeterReading> generated = new ArrayList<>();
        List<TheftAlert> alerts = new ArrayList<>();

        for (Meter m : meters) {
            if ("INACTIVE".equalsIgnoreCase(m.getStatus()) || "DISCONNECTED".equalsIgnoreCase(m.getStatus())) {
                continue;
            }
            Map<String, Object> res = simulateMeter(m.getId(), "AUTO_NORMAL", null, null, null, null, false);
            generated.add((MeterReading) res.get("reading"));
            @SuppressWarnings("unchecked")
            List<TheftAlert> meterAlerts = (List<TheftAlert>) res.get("alerts");
            alerts.addAll(meterAlerts);
        }

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("readingsGenerated", generated.size());
        summary.put("alertsTriggered", alerts.size());
        summary.put("readings", generated);
        summary.put("alerts", alerts);
        summary.put("simulated", true);
        return summary;
    }

    public Map<String, Object> simulateMeter(
            int meterId, String scenario, Double customUnits, Double customSupplied,
            Double customVoltage, Double customCurrent, boolean tamperFlag) throws SQLException {

        Meter meter = meterDAO.findById(meterId);
        if (meter == null) {
            throw new IllegalArgumentException("Meter not found: " + meterId);
        }
        Tariff tariff = tariffDAO.findByConnectionType(meter.getMeterType());
        AbstractSmartMeter smart = MeterFactory.create(meter, tariff);

        double baseUnits = smart.getTypicalIntervalUnits();
        double units;
        double supplied;
        double voltage = smart.getNominalVoltage() + (random.nextDouble() * 6.0 - 3.0);
        double powerFactor = 0.92 + random.nextDouble() * 0.06;
        boolean tamper = tamperFlag;
        String source = "SIMULATED_AUTO";

        String mode = scenario == null ? "AUTO_NORMAL" : scenario.toUpperCase();
        switch (mode) {
            case "MANUAL":
                units = customUnits != null ? Math.max(0.0, customUnits) : baseUnits;
                supplied = customSupplied != null ? Math.max(0.0, customSupplied) : units * 1.02;
                if (customVoltage != null) voltage = customVoltage;
                source = tamper ? "TAMPER_TEST" : "SIMULATED_MANUAL";
                break;
            case "SUPPLY_MISMATCH":
                supplied = customSupplied != null ? customSupplied : 100.0;
                units = customUnits != null ? customUnits : 65.0;
                source = "TAMPER_TEST";
                break;
            case "TAMPER":
                units = round2(baseUnits * 0.35);
                supplied = round2(baseUnits * 1.05);
                voltage = round2(smart.getNominalVoltage() * 0.84);
                powerFactor = 0.78;
                tamper = true;
                source = "TAMPER_TEST";
                break;
            case "DROP":
                units = round2(baseUnits * 0.25);
                supplied = round2(baseUnits * 1.02);
                source = "TAMPER_TEST";
                break;
            case "SPIKE":
                units = round2(baseUnits * (smart.getSpikeMultiplier() + 0.6));
                supplied = round2(units * 1.03);
                source = "TAMPER_TEST";
                break;
            case "ZERO_CONSUMPTION":
                units = 0.0;
                supplied = round2(baseUnits * 0.9);
                source = "TAMPER_TEST";
                break;
            default: // AUTO_NORMAL
                double factor = 0.82 + random.nextDouble() * 0.36;
                units = round2(baseUnits * factor);
                supplied = round2(units * (1.01 + random.nextDouble() * 0.04));
                break;
        }

        double currentAmp = customCurrent != null ? customCurrent
                : round2((units * 1000.0 / 24.0) / Math.max(110.0, voltage));
        double prevReading = meter.getCurrentReadingKwh();
        double newReading = round2(prevReading + units);

        MeterReading reading = new MeterReading();
        reading.setMeterId(meter.getId());
        reading.setMeterCode(meter.getMeterCode());
        reading.setCustomerId(meter.getCustomerId());
        reading.setCustomerName(meter.getCustomerName());
        reading.setPreviousReading(prevReading);
        reading.setCurrentReading(newReading);
        reading.setUnitsConsumed(round2(units));
        reading.setSuppliedEnergyKwh(round2(supplied));
        reading.setVoltage(round2(voltage));
        reading.setCurrentAmp(round2(currentAmp));
        reading.setPowerFactor(round2(powerFactor));
        reading.setTamperFlag(tamper);
        reading.setReadingSource(source);
        reading.setRecordedAt(new Timestamp(System.currentTimeMillis()));

        int readingId = readingDAO.insertReading(reading);
        reading.setId(readingId);

        String updatedStatus = "DISCONNECTED".equalsIgnoreCase(meter.getStatus()) ? "DISCONNECTED" : "ACTIVE";
        meterDAO.updateReadingSnapshot(meter.getId(), newReading, reading.getVoltage(), reading.getCurrentAmp(), updatedStatus);

        if (meter.getCustomerId() != null) {
            ConsumptionRecord cr = new ConsumptionRecord();
            cr.setCustomerId(meter.getCustomerId());
            cr.setMeterId(meter.getId());
            LocalDate today = LocalDate.now();
            cr.setRecordDate(Date.valueOf(today));
            cr.setBillingMonth(today.format(DateTimeFormatter.ofPattern("yyyy-MM")));
            cr.setUnitsKwh(round2(units));
            cr.setPeakHour(18 + random.nextInt(5));
            cr.setPeakLoadKw(round2((reading.getVoltage() * reading.getCurrentAmp()) / 1000.0));
            int eff = tamper ? 45 : Math.max(55, Math.min(98, (int) Math.round(92 - Math.abs(units - baseUnits) / Math.max(1.0, baseUnits) * 20)));
            cr.setEfficiencyScore(eff);
            cr.setSimulated(true);
            consumptionDAO.insertRecord(cr);
        }

        List<TheftAlert> triggered = theftDetectionService.evaluateReading(meter, tariff, reading);

        // High consumption alert notification (even if not full theft spike)
        if (triggered.isEmpty() && units > baseUnits * 1.45) {
            Notification n = new Notification();
            n.setTargetRole("ADMIN");
            n.setCategory("HIGH_CONSUMPTION");
            n.setTitle("Elevated Usage on " + meter.getMeterCode());
            n.setMessage("Simulated reading recorded " + round2(units) + " kWh (above typical " + round2(baseUnits) + " kWh).");
            n.setSeverity("INFO");
            n.setRead(false);
            notificationDAO.insert(n);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("reading", reading);
        result.put("alerts", triggered);
        result.put("simulated", true);
        return result;
    }

    private double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
