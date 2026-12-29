package com.power.model;

import java.sql.Timestamp;

public class MeterReading {
    private int id;
    private int meterId;
    private String meterCode;
    private Integer customerId;
    private String customerName;
    private double previousReading;
    private double currentReading;
    private double unitsConsumed;
    private double suppliedEnergyKwh;
    private double voltage;
    private double currentAmp;
    private double powerFactor;
    private boolean tamperFlag;
    private String readingSource;
    private Timestamp recordedAt;

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public int getMeterId() { return meterId; }
    public void setMeterId(int meterId) { this.meterId = meterId; }

    public String getMeterCode() { return meterCode; }
    public void setMeterCode(String meterCode) { this.meterCode = meterCode; }

    public Integer getCustomerId() { return customerId; }
    public void setCustomerId(Integer customerId) { this.customerId = customerId; }

    public String getCustomerName() { return customerName; }
    public void setCustomerName(String customerName) { this.customerName = customerName; }

    public double getPreviousReading() { return previousReading; }
    public void setPreviousReading(double previousReading) { this.previousReading = previousReading; }

    public double getCurrentReading() { return currentReading; }
    public void setCurrentReading(double currentReading) { this.currentReading = currentReading; }

    public double getUnitsConsumed() { return unitsConsumed; }
    public void setUnitsConsumed(double unitsConsumed) { this.unitsConsumed = unitsConsumed; }

    public double getSuppliedEnergyKwh() { return suppliedEnergyKwh; }
    public void setSuppliedEnergyKwh(double suppliedEnergyKwh) { this.suppliedEnergyKwh = suppliedEnergyKwh; }

    public double getVoltage() { return voltage; }
    public void setVoltage(double voltage) { this.voltage = voltage; }

    public double getCurrentAmp() { return currentAmp; }
    public void setCurrentAmp(double currentAmp) { this.currentAmp = currentAmp; }

    public double getPowerFactor() { return powerFactor; }
    public void setPowerFactor(double powerFactor) { this.powerFactor = powerFactor; }

    public boolean isTamperFlag() { return tamperFlag; }
    public void setTamperFlag(boolean tamperFlag) { this.tamperFlag = tamperFlag; }

    public String getReadingSource() { return readingSource; }
    public void setReadingSource(String readingSource) { this.readingSource = readingSource; }

    public Timestamp getRecordedAt() { return recordedAt; }
    public void setRecordedAt(Timestamp recordedAt) { this.recordedAt = recordedAt; }
}
