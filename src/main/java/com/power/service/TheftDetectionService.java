package com.power.service;

import com.power.dao.CustomerDAO;
import com.power.dao.MeterDAO;
import com.power.dao.MeterReadingDAO;
import com.power.dao.NotificationDAO;
import com.power.dao.TheftAlertDAO;
import com.power.model.AbstractSmartMeter;
import com.power.model.Customer;
import com.power.model.Meter;
import com.power.model.MeterFactory;
import com.power.model.MeterReading;
import com.power.model.Notification;
import com.power.model.Tariff;
import com.power.model.TheftAlert;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * Rule-based Electricity Theft Detection Engine implementing 7 distinct rules
 * using configurable tolerances from Demonstration Tariffs.
 */
public class TheftDetectionService {

    private final TheftAlertDAO alertDAO = new TheftAlertDAO();
    private final NotificationDAO notificationDAO = new NotificationDAO();
    private final MeterReadingDAO readingDAO = new MeterReadingDAO();
    private final MeterDAO meterDAO = new MeterDAO();
    private final CustomerDAO customerDAO = new CustomerDAO();

    public interface DetectionRule {
        TheftAlert evaluate(Meter meter, AbstractSmartMeter smartMeter, MeterReading reading, double historicalAvg);
    }

    private final List<DetectionRule> rules = new ArrayList<>();

    public TheftDetectionService() {
        // Rule 1: Meter Tampering Simulation
        rules.add((meter, smart, reading, avg) -> {
            if (reading.isTamperFlag()) {
                double diff = Math.max(0.0, reading.getSuppliedEnergyKwh() - reading.getUnitsConsumed());
                double pct = reading.getSuppliedEnergyKwh() > 0
                        ? (diff / reading.getSuppliedEnergyKwh()) * 100.0 : 100.0;
                return buildAlert(meter, reading, "Meter Tampering Simulation",
                        diff, pct, "CRITICAL", "Suspicious",
                        "Hardware tamper seal bit triggered on " + meter.getMeterCode()
                                + " (voltage=" + round2(reading.getVoltage()) + "V, PF=" + reading.getPowerFactor() + ").");
            }
            return null;
        });

        // Rule 2: Supplied vs Recorded Energy Difference
        rules.add((meter, smart, reading, avg) -> {
            double supplied = reading.getSuppliedEnergyKwh();
            double recorded = reading.getUnitsConsumed();
            if (supplied > 1.0 && supplied > recorded) {
                double diff = supplied - recorded;
                double pct = (diff / supplied) * 100.0;
                if (pct > smart.getTolerancePercent()) {
                    String severity = pct >= 30.0 ? "CRITICAL" : (pct >= 20.0 ? "HIGH" : "MEDIUM");
                    return buildAlert(meter, reading, "Supplied vs Recorded Mismatch",
                            diff, pct, severity, "Suspicious",
                            "Simulated distribution input was " + round2(supplied) + " kWh while recorded consumption was "
                                    + round2(recorded) + " kWh (" + round2(pct) + "% loss, tolerance "
                                    + round2(smart.getTolerancePercent()) + "%).");
                }
            }
            return null;
        });

        // Rule 3: Meter Reading Mismatch (rollback or delta mismatch)
        rules.add((meter, smart, reading, avg) -> {
            double expectedDelta = reading.getCurrentReading() - reading.getPreviousReading();
            if (reading.getCurrentReading() < reading.getPreviousReading()
                    || Math.abs(expectedDelta - reading.getUnitsConsumed()) > 0.5) {
                double diff = Math.abs(expectedDelta - reading.getUnitsConsumed());
                return buildAlert(meter, reading, "Meter Reading Mismatch",
                        diff, 100.0, "CRITICAL", "Suspicious",
                        "Register rollback or delta mismatch detected: prev=" + round2(reading.getPreviousReading())
                                + ", curr=" + round2(reading.getCurrentReading()) + ", reported units="
                                + round2(reading.getUnitsConsumed()) + " kWh.");
            }
            return null;
        });

        // Rule 4: Suspicious Zero-Consumption Pattern
        rules.add((meter, smart, reading, avg) -> {
            if ("ACTIVE".equalsIgnoreCase(meter.getStatus())
                    && reading.getUnitsConsumed() <= 0.05
                    && reading.getSuppliedEnergyKwh() > 1.0) {
                return buildAlert(meter, reading, "Suspicious Zero-Consumption Pattern",
                        reading.getSuppliedEnergyKwh(), 100.0, "HIGH", "Suspicious",
                        "Active meter recorded near-zero usage (" + round2(reading.getUnitsConsumed())
                                + " kWh) while feeder supplied " + round2(reading.getSuppliedEnergyKwh()) + " kWh.");
            }
            return null;
        });

        // Rule 5: Sudden Abnormal Consumption Drop
        rules.add((meter, smart, reading, avg) -> {
            if (avg > 5.0 && reading.getUnitsConsumed() > 0.05) {
                double dropPct = ((avg - reading.getUnitsConsumed()) / avg) * 100.0;
                if (dropPct >= smart.getDropThresholdPercent()) {
                    double diff = avg - reading.getUnitsConsumed();
                    return buildAlert(meter, reading, "Sudden Abnormal Consumption Drop",
                            diff, dropPct, dropPct >= 65.0 ? "HIGH" : "MEDIUM", "Suspicious",
                            "Usage dropped " + round2(dropPct) + "% to " + round2(reading.getUnitsConsumed())
                                    + " kWh compared with historical average " + round2(avg) + " kWh.");
                }
            }
            return null;
        });

        // Rule 6: Unusual Consumption Spike
        rules.add((meter, smart, reading, avg) -> {
            double baseline = avg > 1.0 ? avg : smart.getTypicalIntervalUnits();
            if (reading.getUnitsConsumed() >= baseline * smart.getSpikeMultiplier()) {
                double diff = reading.getUnitsConsumed() - baseline;
                double pct = (diff / baseline) * 100.0;
                return buildAlert(meter, reading, "Unusual Consumption Spike",
                        diff, pct, "HIGH", "Suspicious",
                        "Consumption spiked to " + round2(reading.getUnitsConsumed())
                                + " kWh (" + round2(reading.getUnitsConsumed() / baseline)
                                + "x baseline of " + round2(baseline) + " kWh).");
            }
            return null;
        });

        // Rule 7: Unusual Usage vs Historical Consumption (voltage/load anomaly band)
        rules.add((meter, smart, reading, avg) -> {
            double nominal = smart.getNominalVoltage();
            double vDiffPct = Math.abs(reading.getVoltage() - nominal) / nominal * 100.0;
            if (reading.getVoltage() > 10.0 && vDiffPct > 12.0) {
                return buildAlert(meter, reading, "Historical & Voltage Profile Anomaly",
                        Math.abs(reading.getUnitsConsumed() - avg), vDiffPct, "MEDIUM", "Suspicious",
                        "Voltage deviated " + round2(vDiffPct) + "% from nominal " + nominal
                                + "V (measured " + round2(reading.getVoltage()) + "V) alongside irregular load.");
            }
            return null;
        });
    }

    public List<TheftAlert> evaluateReading(Meter meter, Tariff tariff, MeterReading reading) throws SQLException {
        AbstractSmartMeter smartMeter = MeterFactory.create(meter, tariff);
        double historicalAvg = readingDAO.getHistoricalAverageUnits(meter.getId());
        if (historicalAvg <= 0.0) {
            historicalAvg = smartMeter.getTypicalIntervalUnits();
        }

        List<TheftAlert> triggered = new ArrayList<>();
        for (DetectionRule rule : rules) {
            TheftAlert alert = rule.evaluate(meter, smartMeter, reading, historicalAvg);
            if (alert != null) {
                int id = alertDAO.insertAlert(alert);
                alert.setId(id);
                triggered.add(alert);
            }
        }

        if (!triggered.isEmpty()) {
            boolean escalate = triggered.stream().anyMatch(
                    a -> "HIGH".equals(a.getSeverity()) || "CRITICAL".equals(a.getSeverity()));
            if (escalate && !"DISCONNECTED".equalsIgnoreCase(meter.getStatus())) {
                meterDAO.updateStatus(meter.getId(), "SUSPICIOUS");
            }
            TheftAlert primary = triggered.get(0);
            Notification adminNotif = new Notification();
            adminNotif.setTargetRole("ADMIN");
            adminNotif.setCategory("THEFT");
            adminNotif.setTitle(primary.getDetectionType() + " on " + meter.getMeterCode());
            adminNotif.setMessage(primary.getDescription());
            adminNotif.setSeverity("CRITICAL".equals(primary.getSeverity()) ? "CRITICAL" : "WARNING");
            adminNotif.setRead(false);
            notificationDAO.insert(adminNotif);

            if (meter.getCustomerId() != null) {
                Customer c = customerDAO.findById(meter.getCustomerId());
                if (c != null && c.getUserId() != null) {
                    Notification custNotif = new Notification();
                    custNotif.setUserId(c.getUserId());
                    custNotif.setTargetRole("CUSTOMER");
                    custNotif.setCategory("ABNORMAL_READING");
                    custNotif.setTitle("Abnormal Usage Alert on " + meter.getMeterCode());
                    custNotif.setMessage("Our smart grid rule engine flagged a " + primary.getDetectionType()
                            + " event for review. Status: " + primary.getInvestigationStatus());
                    custNotif.setSeverity("WARNING");
                    custNotif.setRead(false);
                    notificationDAO.insert(custNotif);
                }
            }
        }
        return triggered;
    }

    private TheftAlert buildAlert(Meter meter, MeterReading reading, String type,
                                  double diffKwh, double variancePct, String severity,
                                  String status, String description) {
        TheftAlert alert = new TheftAlert();
        alert.setMeterId(meter.getId());
        alert.setMeterCode(meter.getMeterCode());
        alert.setCustomerId(meter.getCustomerId());
        alert.setReadingId(reading.getId() > 0 ? reading.getId() : null);
        alert.setDetectionType(type);
        alert.setPreviousReading(round2(reading.getPreviousReading()));
        alert.setCurrentReading(round2(reading.getCurrentReading()));
        alert.setDifferenceKwh(round2(diffKwh));
        alert.setVariancePercent(round2(variancePct));
        alert.setSeverity(severity);
        alert.setInvestigationStatus(status);
        alert.setDescription(description);
        return alert;
    }

    private double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
