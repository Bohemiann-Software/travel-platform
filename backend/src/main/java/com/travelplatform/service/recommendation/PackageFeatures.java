package com.travelplatform.service.recommendation;

import java.math.BigDecimal;
import java.util.Set;

/**
 * What the recommender knows about a package (ER: packages, package_hotels). Plain data, no JPA.
 *
 * @param amenityCodes the amenities of the package's hotels, if known
 * @param active       false = soft-deleted; such a package is never recommended
 */
public record PackageFeatures(long id, String destination, BigDecimal pricePerPerson, int durationDays,
                              Set<String> amenityCodes, boolean active) {

    public PackageFeatures {
        amenityCodes = amenityCodes == null ? Set.of() : Set.copyOf(amenityCodes);
    }
}
