package com.travelplatform.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Something near the hotel and how far away it is, in kilometres. The design
 * flow shows this under the hotel name, which is how a traveller judges a
 * location without opening a map.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LandmarkResponse {

    private String name;

    private String category;

    private Double distanceKm;
}
