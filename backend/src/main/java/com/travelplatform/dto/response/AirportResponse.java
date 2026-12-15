package com.travelplatform.dto.response;

/** An airport the search box can offer. */
public record AirportResponse(String code, String name, String city, String countryCode, String timeZone) {
}
