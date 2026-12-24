package com.travelplatform.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.travelplatform.dto.response.AirportResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AirportCatalogTest {

    private final AirportCatalog catalog = new AirportCatalog(new ObjectMapper());

    @Test
    @DisplayName("Every airport has a unique three letter code and a valid time zone")
    void dataIsConsistent() {
        List<AirportResponse> all = catalog.search("", 500);

        assertThat(all.size()).isGreaterThanOrEqualTo(50);
        assertThat(all).extracting(AirportResponse::code).doesNotHaveDuplicates()
                .allMatch(code -> code.matches("[A-Z]{3}"));
        all.stream().filter(airport -> airport.timeZone() != null).forEach(airport -> assertThat(ZoneId.getAvailableZoneIds()).contains(airport.timeZone()));
    }

    @Test
    @DisplayName("An exact code comes first")
    void exactCodeFirst() {
        assertThat(catalog.search("ist", 5)).first().extracting(AirportResponse::code).isEqualTo("IST");
        assertThat(catalog.search("LHR", 5)).first().extracting(AirportResponse::code).isEqualTo("LHR");
    }

    @Test
    @DisplayName("Matching ignores case and accents")
    void ignoresCaseAndAccents() {
        assertThat(catalog.search("izmir", 5)).extracting(AirportResponse::code).contains("ADB");
        assertThat(catalog.search("İZMİR", 5)).extracting(AirportResponse::code).contains("ADB");
        assertThat(catalog.search("malaga", 5)).extracting(AirportResponse::code).contains("AGP");
    }

    @Test
    @DisplayName("A city with several airports returns all of them")
    void cityWithSeveralAirports() {
        assertThat(catalog.search("london", 10)).extracting(AirportResponse::code)
                .contains("LHR", "LGW", "STN");
    }

    @Test
    @DisplayName("Respects the limit and returns nothing for an unknown text")
    void limitAndUnknown() {
        assertThat(catalog.search("", 3)).hasSize(3);
        assertThat(catalog.search("zzzzzz", 5)).isEmpty();
    }

    @Test
    @DisplayName("Airports beyond the hand written ones are found by city")
    void findsSmallerCities() {
        assertThat(catalog.search("konya", 5)).extracting(AirportResponse::code).contains("KYA");
        assertThat(catalog.search("nevsehir", 5)).extracting(AirportResponse::code).contains("NAV");
    }

    @Test
    @DisplayName("The main airports of a city are not pushed out by small ones with a similar code")
    void mainAirportsFirst() {
        assertThat(catalog.search("par", 8)).extracting(AirportResponse::code).contains("CDG", "ORY");
    }

    @Test
    @DisplayName("Lists the airports of one country")
    void listsACountry() {
        assertThat(catalog.inCountry("tr", 200)).hasSizeGreaterThan(40)
                .allSatisfy(airport -> assertThat(airport.countryCode()).isEqualTo("TR"))
                .extracting(AirportResponse::code).contains("IST", "KYA");
    }

    @Test
    @DisplayName("Finds an airport by code, ignoring case")
    void findsByCode() {
        assertThat(catalog.findByCode("lhr")).get().extracting(AirportResponse::timeZone).isEqualTo("Europe/London");
        assertThat(catalog.findByCode("XXX")).isEmpty();
        assertThat(catalog.findByCode(null)).isEmpty();
    }
}
