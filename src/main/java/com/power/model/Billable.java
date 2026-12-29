package com.power.model;

/**
 * Abstraction for any power entity capable of computing demonstration electricity charges.
 */
public interface Billable {
    double calculateEnergyCharge(double unitsKwh);
    double getTariffRate();
    double getFixedCharge();
    double getAdditionalCharge();
    double getTaxPercent();
}
