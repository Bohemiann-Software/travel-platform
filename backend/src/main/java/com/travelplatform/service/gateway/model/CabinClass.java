package com.travelplatform.service.gateway.model;

/**
 * Cabin class requested in a flight search.
 */
public enum CabinClass {
    ECONOMY("economy"),
    PREMIUM_ECONOMY("premium_economy"),
    BUSINESS("business"),
    FIRST("first");

    private final String providerValue;

    CabinClass(String providerValue) {
        this.providerValue = providerValue;
    }

    /** Value used by travel API providers (Duffel uses lowercase snake case). */
    public String providerValue() {
        return providerValue;
    }
}
