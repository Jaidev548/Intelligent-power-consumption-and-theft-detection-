package com.power.model;

/**
 * Commercial smart meter (230V/240V high-load profile).
 */
public class CommercialMeter extends AbstractSmartMeter {

    public CommercialMeter(int id, String meterCode, double currentReadingKwh, double maxLoadKw, Tariff tariff) {
        super(id, meterCode, currentReadingKwh, maxLoadKw, tariff);
    }

    @Override
    public double getNominalVoltage() { return 230.0; }

    @Override
    public String getConnectionCategory() { return "COMMERCIAL"; }

    @Override
    public double getTypicalIntervalUnits() { return 68.0; }

    @Override
    protected double getDefaultRate() { return 8.75; }

    @Override
    protected double getDefaultFixedCharge() { return 350.0; }

    @Override
    protected double getDefaultAdditionalCharge() { return 95.0; }

    @Override
    protected double getDefaultTaxPercent() { return 8.0; }

    @Override
    protected double getDefaultTolerancePercent() { return 12.0; }
}
