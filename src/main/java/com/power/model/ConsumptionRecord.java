package com.power.model;

import java.sql.Date;
import java.sql.Timestamp;

public class ConsumptionRecord {
    private int id;
    private int customerId;
    private int meterId;
    private Date recordDate;
    private String billingMonth;
    private double unitsKwh;
    private int peakHour;
    private double peakLoadKw;
    private int efficiencyScore;
    private boolean simulated;
    private Timestamp createdAt;

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public int getCustomerId() { return customerId; }
    public void setCustomerId(int customerId) { this.customerId = customerId; }

    public int getMeterId() { return meterId; }
    public void setMeterId(int meterId) { this.meterId = meterId; }

    public Date getRecordDate() { return recordDate; }
    public void setRecordDate(Date recordDate) { this.recordDate = recordDate; }

    public String getBillingMonth() { return billingMonth; }
    public void setBillingMonth(String billingMonth) { this.billingMonth = billingMonth; }

    public double getUnitsKwh() { return unitsKwh; }
    public void setUnitsKwh(double unitsKwh) { this.unitsKwh = unitsKwh; }

    public int getPeakHour() { return peakHour; }
    public void setPeakHour(int peakHour) { this.peakHour = peakHour; }

    public double getPeakLoadKw() { return peakLoadKw; }
    public void setPeakLoadKw(double peakLoadKw) { this.peakLoadKw = peakLoadKw; }

    public int getEfficiencyScore() { return efficiencyScore; }
    public void setEfficiencyScore(int efficiencyScore) { this.efficiencyScore = efficiencyScore; }

    public boolean isSimulated() { return simulated; }
    public void setSimulated(boolean simulated) { this.simulated = simulated; }

    public Timestamp getCreatedAt() { return createdAt; }
    public void setCreatedAt(Timestamp createdAt) { this.createdAt = createdAt; }
}
