package com.travelplatform.entity;

import com.fasterxml.jackson.annotation.JsonCreator;

/** Travel styles defined by glossary v1.2, section 4.6. */
public enum TravelStyle {
    RELAX, CULTURE, ADVENTURE, BUSINESS, FAMILY;

    // Only glossary names are accepted. JSON numbers must never select enum ordinals.
    @JsonCreator
    public static TravelStyle fromName(String name) {
        return valueOf(name);
    }
}
