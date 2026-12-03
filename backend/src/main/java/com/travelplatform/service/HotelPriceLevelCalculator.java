package com.travelplatform.service;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Price level 1 to 5 of a hotel, using the rule the packages module already
 * uses (ER v1.3, decision 20), applied to the nightly price.
 *
 * With {@code n} hotels in the result set and {@code c} hotels cheaper per
 * night, the level is {@code 1 + floor(5 * c / n)}. Hotels with the same
 * nightly price get the same level, so the symbols mean the same thing for
 * hotels and for packages: "how expensive is this compared with the others".
 *
 * Example: nightly prices 800, 1200, 1500, 2500 and 4000 give levels
 * 1, 2, 3, 4 and 5; with ten hotels, two share each level.
 */
@Component
public class HotelPriceLevelCalculator {

    private static final short MIN_LEVEL = 1;
    private static final short MAX_LEVEL = 5;

    /**
     * Levels for the given nightly prices, in the same order as the input.
     * A null price gets a null level instead of being counted as free.
     */
    public List<Short> levels(List<BigDecimal> nightlyPrices) {
        if (nightlyPrices == null || nightlyPrices.isEmpty()) {
            return List.of();
        }

        List<BigDecimal> known = nightlyPrices.stream()
                .filter(price -> price != null)
                .sorted(Comparator.naturalOrder())
                .toList();

        if (known.isEmpty()) {
            return nightlyPrices.stream().map(price -> (Short) null).toList();
        }

        int total = known.size();
        Map<BigDecimal, Short> levelByPrice = new HashMap<>();
        List<Short> levels = new ArrayList<>(nightlyPrices.size());

        for (BigDecimal price : nightlyPrices) {
            if (price == null) {
                levels.add(null);
                continue;
            }
            levels.add(levelByPrice.computeIfAbsent(price, value -> {
                long cheaper = known.stream().filter(other -> other.compareTo(value) < 0).count();
                long level = 1 + (5 * cheaper) / total;
                return (short) Math.min(Math.max(level, MIN_LEVEL), MAX_LEVEL);
            }));
        }
        return levels;
    }
}
