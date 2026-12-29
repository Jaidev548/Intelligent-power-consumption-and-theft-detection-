package com.power.model;

import java.sql.Date;
import java.sql.Timestamp;

public class Meter {
    private int id;
    private String meterCode;
    private Integer customerId;
    private String customerName;
    private String customerCode;
    private String meterType;
    private String location;
    private double nominalVoltage;
    private double maxLoadKw;
    private double currentReadingKwh;
    private double lastVoltage;
    private double lastCurrent;
    private String status;
    private Date installedAt;
    private Timestamp lastReadingAt;
    private Timestamp createdAt;

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public String getMeterCode() { return meterCode; }
    public void setMeterCode(String meterCode) { this.meterCode = meterCode; }

    public Integer getCustomerId() { return customerId; }
    public void setCustomerId(Integer customerId) { this.customerId = customerId; }

    public String getCustomerName() { return customerName; }
    public void setCustomerName(String customerName) { this.customerName = customerName; }

    public String getCustomerCode() { return customerCode; }
    public void setCustomerCode(String customerCode) { this.customerCode = customerCode; }

    public String getMeterType() { return meterType; }
    public void setMeterType(String meterType) { this.meterType = meterType; }

    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }

    public double getNominalVoltage() { return nominalVoltage; }
    public void setNominalVoltage(double nominalVoltage) { this.nominalVoltage = nominalVoltage; }

    public double getMaxLoadKw() { return maxLoadKw; }
    public void setMaxLoadKw(double maxLoadKw) { this.maxLoadKw = maxLoadKw; }

    public double getCurrentReadingKwh() { return currentReadingKwh; }
    public void setCurrentReadingKwh(double currentReadingKwh) { this.currentReadingKwh = currentReadingKwh; }

    public double getLastVoltage() { return lastVoltage; }
    public void setLastVoltage(double lastVoltage) { this.lastVoltage = lastVoltage; }

    public double getLastCurrent() { return lastCurrent; }
    public void setLastCurrent(double lastCurrent) { this.lastCurrent = lastCurrent; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public Date getInstalledAt() { return installedAt; }
    public void setInstalledAt(Date installedAt) { this.installedAt = installedAt; }

    public Timestamp getLastReadingAt() { return lastReadingAt; }
    public void setLastReadingAt(Timestamp lastReadingAt) { this.lastReadingAt = lastReadingAt; }

    public Timestamp getCreatedAt() { return createdAt; }
    public void setCreatedAt(Timestamp createdAt) { this.createdAt = createdAt; }
}
