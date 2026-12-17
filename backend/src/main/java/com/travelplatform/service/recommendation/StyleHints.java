package com.travelplatform.service.recommendation;

import com.travelplatform.entity.TravelStyle;

import java.util.Map;
import java.util.Set;

/**
 * Hotels and packages have no "style" column, so a travel style affects rankings only through amenities that suit it
 * (ER v1.3 "Value meanings"). A hinted amenity counts half as much as an amenity the user picked.
 */
final class StyleHints {

    static final double HINT_WEIGHT = 0.5;

    private static final Map<TravelStyle, Set<String>> HINTS = Map.of(
            TravelStyle.RELAX, Set.of("SPA", "POOL"),
            TravelStyle.CULTURE, Set.of(),
            TravelStyle.ADVENTURE, Set.of(),
            TravelStyle.BUSINESS, Set.of("WIFI", "AIRPORT_SHUTTLE"),
            TravelStyle.FAMILY, Set.of("POOL", "PARKING"));

    private StyleHints() {
    }

    static Set<String> amenitiesFor(TravelStyle style) {
        return style == null ? Set.of() : HINTS.getOrDefault(style, Set.of());
    }
}
