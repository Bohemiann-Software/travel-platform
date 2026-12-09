package com.travelplatform.mapper;

import com.travelplatform.dto.response.HotelSummaryResponse;
import com.travelplatform.dto.response.PackageResponse;
import com.travelplatform.entity.TravelPackage;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class PackageMapperTest {

    @Test
    void mapsHotelDisplayNamesIntoPackageResponse() {
        TravelPackage travelPackage = TravelPackage.builder()
                .id(1L)
                .hotels(Set.of(new TravelPackage.PackageHotel(7L, (short) 2)))
                .build();
        HotelSummaryResponse hotel = HotelSummaryResponse.builder()
                .hotelId(7L)
                .name("Istanbul Grand Hotel")
                .build();

        PackageResponse response = new PackageMapper().toResponse(travelPackage, Map.of(7L, hotel));

        assertThat(response.getHotels())
                .extracting(PackageResponse.Hotel::getName)
                .containsExactly("Istanbul Grand Hotel");
    }
}
