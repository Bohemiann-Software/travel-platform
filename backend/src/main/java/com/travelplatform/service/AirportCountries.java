package com.travelplatform.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Which country an airport code belongs to, read once from the same list the airport search uses. Used to tell
 * where a package starts, so visitors can see the packages that fly from their own country.
 */
public final class AirportCountries {

    private static final String DATA_LOCATION = "data/airports.json";
    private static volatile Map<String, String> byCode;

    private AirportCountries() {
    }

    /** The two-letter country code of the airport with this IATA code, if it is in the list. */
    public static Optional<String> countryOf(String airportCode) {
        if (airportCode == null || airportCode.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(codes().get(airportCode.trim().toUpperCase(Locale.ROOT)));
    }

    private static Map<String, String> codes() {
        Map<String, String> loaded = byCode;
        if (loaded == null) {
            loaded = load();
            byCode = loaded;
        }
        return loaded;
    }

    private static Map<String, String> load() {
        Map<String, String> result = new HashMap<>();
        try (InputStream stream = new ClassPathResource(DATA_LOCATION).getInputStream()) {
            Data data = new ObjectMapper().readValue(stream, Data.class);
            if (data.airports() != null) {
                for (Airport airport : data.airports()) {
                    if (airport.code() != null && airport.countryCode() != null) {
                        result.put(airport.code().toUpperCase(Locale.ROOT), airport.countryCode());
                    }
                }
            }
        } catch (IOException cause) {
            // without the list no package gets a start country; the pages still work
            return Map.of();
        }
        return Map.copyOf(result);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Data(List<Airport> airports) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Airport(String code, String countryCode) {
    }
}
