package com.travelplatform.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.travelplatform.dto.response.AirportResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.text.Normalizer;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * The airports the search box offers, read once from {@code classpath:data/airports.json}.
 *
 * It is a fixed list on purpose: the provider searches by IATA code and has no airport
 * lookup of its own, and a list of the main European and intercontinental airports is
 * enough for the demo. Matching ignores case and accents, so "izmir" finds İzmir.
 */
@Slf4j
@Service
public class AirportCatalog {

    private static final String DATA_LOCATION = "data/airports.json";

    private final List<AirportResponse> airports;

    public AirportCatalog(ObjectMapper objectMapper) {
        this.airports = load(objectMapper);
        log.info("AirportCatalog loaded {} airports", airports.size());
    }

    private static List<AirportResponse> load(ObjectMapper objectMapper) {
        try (InputStream stream = new ClassPathResource(DATA_LOCATION).getInputStream()) {
            Data data = objectMapper.readValue(stream, Data.class);
            return data.airports() == null ? List.of() : List.copyOf(data.airports());
        } catch (IOException cause) {
            throw new IllegalStateException("Airport data " + DATA_LOCATION + " could not be read", cause);
        }
    }

    /**
     * Airports matching the text, best match first: exact code, then code or city prefix,
     * then any part of the city, airport name or country code. Equal matches keep file order,
     * which has the hand written main airports first, then the large ones. An empty text returns
     * the list in file order (Türkiye first), cut to {@code limit}.
     */
    public List<AirportResponse> search(String query, int limit) {
        int max = Math.max(1, limit);
        String needle = normalize(query);
        if (needle.isEmpty()) {
            return airports.stream().limit(max).toList();
        }
        return airports.stream()
                .filter(airport -> rank(airport, needle) < NO_MATCH)
                .sorted(Comparator.comparingInt(airport -> rank(airport, needle)))
                .limit(max)
                .toList();
    }

    /** The airports of one country, in file order (main ones first). */
    public List<AirportResponse> inCountry(String countryCode, int limit) {
        return airports.stream()
                .filter(airport -> airport.countryCode().equalsIgnoreCase(countryCode.trim()))
                .limit(Math.max(1, limit))
                .toList();
    }

    /** The airport with this IATA code, if it is in the list. */
    public java.util.Optional<AirportResponse> findByCode(String code) {
        if (code == null) {
            return java.util.Optional.empty();
        }
        return airports.stream().filter(airport -> airport.code().equalsIgnoreCase(code.trim())).findFirst();
    }

    private static final int NO_MATCH = 99;

    private static int rank(AirportResponse airport, String needle) {
        String code = normalize(airport.code());
        String city = normalize(airport.city());
        if (code.equals(needle)) {
            return 0;
        }
        if (code.startsWith(needle) || city.startsWith(needle)) {
            return 1;
        }
        if (city.contains(needle) || normalize(airport.name()).contains(needle)
                || normalize(airport.countryCode()).equals(needle)) {
            return 2;
        }
        return NO_MATCH;
    }

    private static String normalize(String text) {
        if (text == null) {
            return "";
        }
        String decomposed = Normalizer.normalize(text.trim(), Normalizer.Form.NFD);
        return decomposed.replaceAll("\\p{M}", "").replace('ı', 'i').toLowerCase(Locale.ROOT);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Data(List<AirportResponse> airports) {
    }
}
