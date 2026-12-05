package com.travelplatform.service.gateway.model;

import java.util.Locale;

/**
 * Normalized board type of a room offer.
 *
 * Providers use their own short codes (LiteAPI returns RO, BI, HB, FB, AI), so
 * they are mapped onto these values once, in the provider adapter, and the rest
 * of the platform only sees this enumeration. An unknown code becomes
 * {@link #UNKNOWN} instead of being dropped, so a filter can still show the
 * offer and the user is not told something untrue about it.
 */
public enum BoardType {
    ROOM_ONLY,
    BREAKFAST,
    HALF_BOARD,
    FULL_BOARD,
    ALL_INCLUSIVE,
    UNKNOWN;

    public static BoardType fromProviderCode(String code) {
        if (code == null) {
            return UNKNOWN;
        }
        return switch (code.trim().toUpperCase(Locale.ROOT)) {
            case "RO", "ROOM_ONLY" -> ROOM_ONLY;
            case "BI", "BB", "BREAKFAST" -> BREAKFAST;
            case "HB", "HALF_BOARD" -> HALF_BOARD;
            case "FB", "FULL_BOARD" -> FULL_BOARD;
            case "AI", "ALL_INCLUSIVE" -> ALL_INCLUSIVE;
            default -> UNKNOWN;
        };
    }
}
