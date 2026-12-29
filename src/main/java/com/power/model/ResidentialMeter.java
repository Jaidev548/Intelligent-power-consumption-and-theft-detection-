package com.power.model;

/**
 * Residential smart meter (230V single-phase profile).
 */
public class ResidentialMeter extends AbstractSmartMeter {

    public ResidentialMeter(int id, String meterCode, double currentReadingKwh, double maxLoadKw, Tariff tariff) {
        super(id, meterCode, currentReadingKwh, maxLoadKw, tariff);
    }

    @Override
    public double getNominalVoltage() { return 230.0; }

    @Override
    public String getConnectionCategory() { return "RESIDENTIAL"; }

    @Override
    public double getTypicalIntervalUnits() { return 18.5; }

    @Override
    protected double getDefaultRate() { return 6.50; }

    @Override
    protected double getDefaultFixedCharge() { return 120.0; }

    @Override
    protected double getDefaultAdditionalCharge() { return 35.0; }

    @Override
    protected double getDefaultTaxPercent() { return 5.0; }

    @Override
    protected double getDefaultTolerancePercent() { return 15.0; }
}
