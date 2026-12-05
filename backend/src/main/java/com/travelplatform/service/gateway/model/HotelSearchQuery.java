package com.travelplatform.service.gateway.model;

import java.time.LocalDate;
import java.util.Locale;

/**
 * What a provider needs in order to return hotel offers. It carries only the
 * provider-relevant part of a search; filtering, sorting and paging stay in the
 * service layer, so two providers cannot disagree about them.
 *
 * @param city         city name, for example Istanbul
 * @param countryCode  ISO country code, for example TR
 * @param checkIn      first night
 * @param checkOut     departure day (exclusive)
 * @param adults       number of adults, at least 1
 * @param rooms        number of rooms, at least 1
 * @param currency     currency the prices are requested in, for example EUR
 */
public record HotelSearchQuery(
        String city,
        String countryCode,
        LocalDate checkIn,
        LocalDate checkOut,
        int adults,
        int rooms,
        String currency
) {

    /** Number of nights, which is what a nightly price is derived from. */
    public long nights() {
        if (checkIn == null || checkOut == null) {
            return 1;
        }
        long nights = checkOut.toEpochDay() - checkIn.toEpochDay();
        return Math.max(nights, 1);
    }

    /** Cache key: the same city, dates and occupancy give the same offers. */
    public String cacheKey() {
        return String.join("|",
                city == null ? "" : city.trim().toLowerCase(Locale.ROOT),
                countryCode == null ? "" : countryCode.trim().toUpperCase(Locale.ROOT),
                String.valueOf(checkIn),
                String.valueOf(checkOut),
                String.valueOf(adults),
                String.valueOf(rooms),
                currency == null ? "" : currency.trim().toUpperCase(Locale.ROOT));
    }
}
