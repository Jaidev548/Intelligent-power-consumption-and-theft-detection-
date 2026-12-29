package com.power.model;

import java.sql.Timestamp;

public class Tariff {
    private int id;
    private String tariffName;
    private String connectionType;
    private double ratePerKwh;
    private double fixedCharge;
    private double additionalCharge;
    private double taxPercent;
    private double tolerancePercent;
    private double dropThresholdPercent;
    private double spikeMultiplier;
    private boolean demoTariff;
    private Timestamp updatedAt;

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public String getTariffName() { return tariffName; }
    public void setTariffName(String tariffName) { this.tariffName = tariffName; }

    public String getConnectionType() { return connectionType; }
    public void setConnectionType(String connectionType) { this.connectionType = connectionType; }

    public double getRatePerKwh() { return ratePerKwh; }
    public void setRatePerKwh(double ratePerKwh) { this.ratePerKwh = ratePerKwh; }

    public double getFixedCharge() { return fixedCharge; }
    public void setFixedCharge(double fixedCharge) { this.fixedCharge = fixedCharge; }

    public double getAdditionalCharge() { return additionalCharge; }
    public void setAdditionalCharge(double additionalCharge) { this.additionalCharge = additionalCharge; }

    public double getTaxPercent() { return taxPercent; }
    public void setTaxPercent(double taxPercent) { this.taxPercent = taxPercent; }

    public double getTolerancePercent() { return tolerancePercent; }
    public void setTolerancePercent(double tolerancePercent) { this.tolerancePercent = tolerancePercent; }

    public double getDropThresholdPercent() { return dropThresholdPercent; }
    public void setDropThresholdPercent(double dropThresholdPercent) { this.dropThresholdPercent = dropThresholdPercent; }

    public double getSpikeMultiplier() { return spikeMultiplier; }
    public void setSpikeMultiplier(double spikeMultiplier) { this.spikeMultiplier = spikeMultiplier; }

    public boolean isDemoTariff() { return demoTariff; }
    public void setDemoTariff(boolean demoTariff) { this.demoTariff = demoTariff; }

    public Timestamp getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Timestamp updatedAt) { this.updatedAt = updatedAt; }
}
