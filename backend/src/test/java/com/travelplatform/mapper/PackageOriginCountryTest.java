package com.travelplatform.mapper;

import com.travelplatform.entity.TravelPackage;
import com.travelplatform.service.AirportCountries;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PackageOriginCountryTest {

    @Test
    void knownAirportGivesTheCountryAndIsCaseInsensitive() {
        assertThat(AirportCountries.countryOf("IST")).contains("TR");
        assertThat(AirportCountries.countryOf(" ist ")).contains("TR");
        assertThat(AirportCountries.countryOf("SVO")).contains("RU");
    }

    @Test
    void unknownOrMissingCodeGivesNothing() {
        assertThat(AirportCountries.countryOf("ZZZ")).isEmpty();
        assertThat(AirportCountries.countryOf(null)).isEmpty();
        assertThat(AirportCountries.countryOf("")).isEmpty();
    }

    @Test
    void packageResponseCarriesTheStartCountryOfItsFirstFlight() {
        TravelPackage travelPackage = TravelPackage.builder()
                .id(1L)
                .pricePerPerson(new BigDecimal("100.00"))
                .title("Paris")
                .destination("Paris")
                .flights(List.of(new TravelPackage.PackageFlight(1L, "IST", "CDG", "TK")))
                .build();

        assertThat(new PackageMapper().toResponse(travelPackage).getOriginCountryCode()).isEqualTo("TR");
    }

    @Test
    void legacyCityNameOriginResolvesToCountryCode() {
        assertThat(AirportCountries.countryOfOrigin("Istanbul")).contains("TR");
        assertThat(AirportCountries.countryOfOrigin("Izmir")).contains("TR");

        TravelPackage travelPackage = TravelPackage.builder()
                .id(2L)
                .pricePerPerson(new BigDecimal("100.00"))
                .title("Bohemia Week")
                .destination("Denver")
                .flights(List.of(new TravelPackage.PackageFlight(1L, "Istanbul", "Denver", "TK")))
                .build();

        assertThat(new PackageMapper().toResponse(travelPackage).getOriginCountryCode()).isEqualTo("TR");
    }
}
