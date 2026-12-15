package com.travelplatform.service.recommendation;

import java.math.BigDecimal;
import java.util.List;

/** ER decision 20: rank daily prices against all active offers, including those already booked. */
final class PriceLevels {
    private final List<PackageFeatures> priced;

    PriceLevels(List<PackageFeatures> catalog) {
        priced = catalog.stream()
                .filter(PackageFeatures::active)
                .filter(PriceLevels::hasDailyPrice)
                .sorted(PriceLevels::compareDaily)
                .toList();
    }

    Integer levelOf(PackageFeatures offer) {
        if (priced.isEmpty() || !hasDailyPrice(offer)) {
            return null;
        }
        // Find the first equal or higher daily price. Equal prices share the same level.
        int low = 0;
        int high = priced.size();
        while (low < high) {
            int mid = (low + high) >>> 1;
            if (compareDaily(priced.get(mid), offer) < 0) {
                low = mid + 1;
            } else {
                high = mid;
            }
        }
        // A historical package may cost more than every offer currently available.
        return Math.min(5, 1 + (int) (5L * low / priced.size()));
    }

    private static boolean hasDailyPrice(PackageFeatures offer) {
        return offer.pricePerPerson() != null && offer.pricePerPerson().signum() >= 0 && offer.durationDays() > 0;
    }

    // Cross multiplication compares the ratios exactly, even for repeating decimals.
    private static int compareDaily(PackageFeatures a, PackageFeatures b) {
        return a.pricePerPerson().multiply(BigDecimal.valueOf(b.durationDays()))
                .compareTo(b.pricePerPerson().multiply(BigDecimal.valueOf(a.durationDays())));
    }
}
