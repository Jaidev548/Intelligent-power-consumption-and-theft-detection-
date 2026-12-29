package com.power.model;

/**
 * Abstraction for smart meter endpoints monitored by the theft detection engine.
 */
public interface TheftDetectable {
    double getTolerancePercent();
    double getDropThresholdPercent();
    double getSpikeMultiplier();
    double getNominalVoltage();
    String getConnectionCategory();
}
