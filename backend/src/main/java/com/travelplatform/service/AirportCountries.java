package com.travelplatform.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.io.InputStream;
import java.text.Normalizer;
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
    private static volatile Lookup lookup;

    private AirportCountries() {
    }

    /** The two-letter country code of the airport with this IATA code, if it is in the list. */
    public static Optional<String> countryOf(String airportCode) {
        if (airportCode == null || airportCode.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(lookup().byCode().get(airportCode.trim().toUpperCase(Locale.ROOT)));
    }

    /**
     * The two-letter country code of an airport IATA code or a city name (for legacy packages that stored
     * a city like "Istanbul" or "Izmir" instead of an IATA code).
     */
    public static Optional<String> countryOfOrigin(String airportOrCity) {
        Optional<String> byCode = countryOf(airportOrCity);
        if (byCode.isPresent() || airportOrCity == null || airportOrCity.isBlank()) {
            return byCode;
        }
        return Optional.ofNullable(lookup().byCity().get(normalizeCity(airportOrCity)));
    }

    private static Lookup lookup() {
        Lookup loaded = lookup;
        if (loaded == null) {
            loaded = load();
            lookup = loaded;
        }
        return loaded;
    }

    private static Lookup load() {
        Map<String, String> byCode = new HashMap<>();
        Map<String, String> byCity = new HashMap<>();
        try (InputStream stream = new ClassPathResource(DATA_LOCATION).getInputStream()) {
            Data data = new ObjectMapper().readValue(stream, Data.class);
            if (data.airports() != null) {
                for (Airport airport : data.airports()) {
                    if (airport.code() != null && airport.countryCode() != null) {
                        byCode.put(airport.code().toUpperCase(Locale.ROOT), airport.countryCode());
                    }
                    if (airport.city() != null && airport.countryCode() != null) {
                        byCity.putIfAbsent(normalizeCity(airport.city()), airport.countryCode());
                    }
                }
            }
        } catch (IOException cause) {
            // without the list no package gets a start country; the pages still work
            return new Lookup(Map.of(), Map.of());
        }
        return new Lookup(Map.copyOf(byCode), Map.copyOf(byCity));
    }

    private static String normalizeCity(String city) {
        return Normalizer.normalize(city, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .replace('ı', 'i')
                .replace('İ', 'I')
                .toLowerCase(Locale.ROOT)
                .trim();
    }

    private record Lookup(Map<String, String> byCode, Map<String, String> byCity) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Data(List<Airport> airports) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Airport(String code, String city, String countryCode) {
    }
}
