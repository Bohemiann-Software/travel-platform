package com.travelplatform.service.gateway;

import com.travelplatform.service.gateway.model.HotelOffer;
import com.travelplatform.service.gateway.model.HotelSearchQuery;

import java.util.List;

/**
 * Source of hotel offers.
 *
 * This is one of the few places where an interface is justified by the backend
 * architecture rules: there are several implementations and the running one is
 * chosen by configuration ({@code app.hotels.provider=liteapi|mock}). Tests and
 * CI always run against the mock, so the pipeline never depends on a sandbox
 * (travel API research v1.0, section 5).
 */
public interface HotelProvider {

    /** Name written into {@code HotelOffer.source()}, for example LITEAPI. */
    String source();

    /**
     * One offer per hotel of the city for the given stay, which is the cheapest
     * room option of that hotel.
     *
     * @throws ProviderUnavailableException when the provider cannot be reached,
     *         is rate limited or answers with an error
     */
    List<HotelOffer> searchByCity(HotelSearchQuery query);

    /**
     * Every room option of one hotel for the same stay, used by the detail page.
     * An empty list means the hotel has no availability for those dates.
     *
     * @throws ProviderUnavailableException as above
     */
    List<HotelOffer> findRoomOffers(String externalId, HotelSearchQuery query);
}
