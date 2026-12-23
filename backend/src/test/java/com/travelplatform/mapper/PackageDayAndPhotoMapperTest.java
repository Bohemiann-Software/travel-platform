package com.travelplatform.mapper;

import com.travelplatform.dto.response.HotelSummaryResponse;
import com.travelplatform.dto.response.PackageResponse;
import com.travelplatform.entity.TravelPackage;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class PackageDayAndPhotoMapperTest {

    @Test
    void keepsPhotoAddressesOnePerLine() {
        assertThat(PackageMapper.joinUrls(List.of("https://a/1.jpg", " https://a/2.jpg "))).isEqualTo("https://a/1.jpg\nhttps://a/2.jpg");
        assertThat(PackageMapper.splitUrls("https://a/1.jpg\r\n\nhttps://a/2.jpg\n")).containsExactly("https://a/1.jpg", "https://a/2.jpg");
        assertThat(PackageMapper.joinUrls(List.of())).isNull();
        assertThat(PackageMapper.splitUrls(null)).isEmpty();
    }

    @Test
    void mapsDayTextsInDayOrderAndTheStayDescriptionAndPage() {
        TravelPackage.PackageHotel hotel = new TravelPackage.PackageHotel(
                7L, (short) 2, 0, null, null, null, "Lovely stay", "https://a/1.jpg");
        TravelPackage travelPackage = TravelPackage.builder()
                .id(1L)
                .pricePerPerson(new BigDecimal("100.00"))
                .hotels(Set.of(hotel))
                .days(new LinkedHashSet<>(List.of(
                        new TravelPackage.PackageDay((short) 2, "Old town", "Walk"),
                        new TravelPackage.PackageDay((short) 1, "Arrival", "Check in"))))
                .build();
        HotelSummaryResponse details = HotelSummaryResponse.builder()
                .hotelId(7L).name("Grand").source("liteapi").externalId("lp1").city("Lisbon").build();

        PackageResponse response = new PackageMapper().toResponse(travelPackage, Map.of(7L, details));

        assertThat(response.getDays()).extracting(PackageResponse.Day::getTitle).containsExactly("Arrival", "Old town");
        PackageResponse.Hotel mapped = response.getHotels().get(0);
        assertThat(mapped.getDescription()).isEqualTo("Lovely stay");
        assertThat(mapped.getPhotoUrls()).containsExactly("https://a/1.jpg");
        assertThat(mapped.getSource()).isEqualTo("liteapi");
        assertThat(mapped.getExternalId()).isEqualTo("lp1");
    }
}
