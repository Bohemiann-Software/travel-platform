package com.travelplatform.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * One photograph of a hotel. The caption is what the provider says is in the
 * picture, and the page uses it as the alt text, so a gallery still means
 * something to somebody who cannot see it. It may be null, and then the page
 * falls back to the hotel name.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class HotelImageResponse {

    private String url;

    private String caption;
}
