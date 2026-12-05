package com.travelplatform.service.gateway;

import com.travelplatform.service.gateway.model.HotelContent;
import com.travelplatform.service.gateway.model.HotelOffer;
import com.travelplatform.service.gateway.model.HotelSearchQuery;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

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

    /**
     * Amenity codes of the given hotels, already mapped onto our reference list
     * (ER v1.3). Availability and amenities come from different endpoints at
     * some providers, which is why this is a separate call: the service asks
     * for amenities only when it needs them, so a plain search stays one call.
     *
     * The returned map is keyed by the provider's hotel identifier and may omit
     * hotels the provider knows nothing about. A provider that cannot supply
     * amenities returns an empty map rather than inventing codes.
     *
     * @throws ProviderUnavailableException as above
     */
    default Map<String, Set<String>> amenityCodesFor(Collection<String> externalIds) {
        return Map.of();
    }

    /**
     * Description, photographs and nearby landmarks of one hotel, which the
     * detail page shows around the room options.
     *
     * This is a second optional capability, declared the same way as
     * {@code amenityCodesFor}: a provider that has no descriptive content
     * returns {@link Optional#empty()} rather than inventing any, and nothing
     * above the gateway has to ask which provider it is talking to. The detail
     * page is built to work without it, so the service treats a failure here
     * as "no content" rather than as a failed request.
     *
     * @throws ProviderUnavailableException when the provider cannot be reached
     */
    default Optional<HotelContent> contentFor(String externalId) {
        return Optional.empty();
    }
}
