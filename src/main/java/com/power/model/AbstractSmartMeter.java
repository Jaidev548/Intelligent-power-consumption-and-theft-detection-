package com.power.model;

/**
 * Abstract base class representing a smart electricity meter in the grid.
 * Subclasses specialize nominal voltage, demonstration tariff behavior, and theft tolerances.
 */
public abstract class AbstractSmartMeter implements Billable, TheftDetectable {

    private int id;
    private String meterCode;
    private double currentReadingKwh;
    private double maxLoadKw;
    protected Tariff tariff;

    protected AbstractSmartMeter(int id, String meterCode, double currentReadingKwh, double maxLoadKw, Tariff tariff) {
        this.id = id;
        this.meterCode = meterCode;
        this.currentReadingKwh = Math.max(0.0, currentReadingKwh);
        this.maxLoadKw = Math.max(1.0, maxLoadKw);
        this.tariff = tariff;
    }

    public int getId() {
        return id;
    }

    public String getMeterCode() {
        return meterCode;
    }

    public double getCurrentReadingKwh() {
        return currentReadingKwh;
    }

    public double getMaxLoadKw() {
        return maxLoadKw;
    }

    @Override
    public double calculateEnergyCharge(double unitsKwh) {
        double safeUnits = Math.max(0.0, unitsKwh);
        return Math.round(safeUnits * getTariffRate() * 100.0) / 100.0;
    }

    @Override
    public double getTariffRate() {
        return tariff != null ? tariff.getRatePerKwh() : getDefaultRate();
    }

    @Override
    public double getFixedCharge() {
        return tariff != null ? tariff.getFixedCharge() : getDefaultFixedCharge();
    }

    @Override
    public double getAdditionalCharge() {
        return tariff != null ? tariff.getAdditionalCharge() : getDefaultAdditionalCharge();
    }

    @Override
    public double getTaxPercent() {
        return tariff != null ? tariff.getTaxPercent() : getDefaultTaxPercent();
    }

    @Override
    public double getTolerancePercent() {
        return tariff != null ? tariff.getTolerancePercent() : getDefaultTolerancePercent();
    }

    @Override
    public double getDropThresholdPercent() {
        return tariff != null ? tariff.getDropThresholdPercent() : 45.0;
    }

    @Override
    public double getSpikeMultiplier() {
        return tariff != null ? tariff.getSpikeMultiplier() : 2.5;
    }

    public double calculateTotalBill(double unitsKwh) {
        double energy = calculateEnergyCharge(unitsKwh);
        double subTotal = energy + getFixedCharge() + getAdditionalCharge();
        double tax = subTotal * (getTaxPercent() / 100.0);
        return Math.round((subTotal + tax) * 100.0) / 100.0;
    }

    public abstract double getTypicalIntervalUnits();
    protected abstract double getDefaultRate();
    protected abstract double getDefaultFixedCharge();
    protected abstract double getDefaultAdditionalCharge();
    protected abstract double getDefaultTaxPercent();
    protected abstract double getDefaultTolerancePercent();
}
