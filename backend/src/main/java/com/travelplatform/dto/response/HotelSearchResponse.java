package com.travelplatform.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.util.List;

/**
 * A page of hotel search results.
 *
 * {@code fallbackData} is true when the external provider could not answer and
 * the page was served from seeded data (FR-13), so the user interface can say
 * so instead of presenting it as live availability.
 */
@Getter
@Builder
public class HotelSearchResponse {

    private List<HotelSummaryResponse> content;
    private int page;
    private int size;
    private long totalElements;
    private int totalPages;

    /** Nights the prices were calculated for. */
    private long nights;

    private boolean fallbackData;
}
