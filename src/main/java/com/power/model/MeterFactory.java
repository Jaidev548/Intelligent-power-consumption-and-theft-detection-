package com.power.model;

/**
 * Factory creating polymorphic AbstractSmartMeter instances by meter type.
 */
public class MeterFactory {

    public static AbstractSmartMeter create(Meter meter, Tariff tariff) {
        String type = meter.getMeterType() == null ? "RESIDENTIAL" : meter.getMeterType().toUpperCase();
        switch (type) {
            case "COMMERCIAL":
                return new CommercialMeter(meter.getId(), meter.getMeterCode(),
                        meter.getCurrentReadingKwh(), meter.getMaxLoadKw(), tariff);
            case "INDUSTRIAL":
                return new IndustrialMeter(meter.getId(), meter.getMeterCode(),
                        meter.getCurrentReadingKwh(), meter.getMaxLoadKw(), tariff);
            default:
                return new ResidentialMeter(meter.getId(), meter.getMeterCode(),
                        meter.getCurrentReadingKwh(), meter.getMaxLoadKw(), tariff);
        }
    }
}
