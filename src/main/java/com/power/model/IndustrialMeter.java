package com.power.model;

/**
 * Industrial smart meter (415V three-phase HT profile).
 */
public class IndustrialMeter extends AbstractSmartMeter {

    public IndustrialMeter(int id, String meterCode, double currentReadingKwh, double maxLoadKw, Tariff tariff) {
        super(id, meterCode, currentReadingKwh, maxLoadKw, tariff);
    }

    @Override
    public double getNominalVoltage() { return 415.0; }

    @Override
    public String getConnectionCategory() { return "INDUSTRIAL"; }

    @Override
    public double getTypicalIntervalUnits() { return 165.0; }

    @Override
    protected double getDefaultRate() { return 10.25; }

    @Override
    protected double getDefaultFixedCharge() { return 850.0; }

    @Override
    protected double getDefaultAdditionalCharge() { return 240.0; }

    @Override
    protected double getDefaultTaxPercent() { return 10.0; }

    @Override
    protected double getDefaultTolerancePercent() { return 10.0; }
}
