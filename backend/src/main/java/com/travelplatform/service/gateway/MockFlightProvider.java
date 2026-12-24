package com.travelplatform.service.gateway;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.travelplatform.service.gateway.model.FlightOffer;
import com.travelplatform.service.gateway.model.FlightSearchCriteria;

import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Optional;

/**
 * Flight provider backed by sample files in src/main/resources/mock/flights.
 * Each file is a real Duffel offer request response named {ORIGIN}-{DESTINATION}.json.
 * To support another route, add one file. Unknown routes return no offers.
 * This is the default provider, so tests, CI and offline demos never need network access.
 */
public class MockFlightProvider implements FlightProvider {

    static final String PROVIDER_NAME = "mock";
    private static final String BASE_PATH = "mock/flights/";

    private final ObjectMapper objectMapper;
    private final DuffelOfferMapper mapper = new DuffelOfferMapper(PROVIDER_NAME);

    public MockFlightProvider(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public List<FlightOffer> search(FlightSearchCriteria criteria) {
        ClassPathResource resource =
                new ClassPathResource(BASE_PATH + criteria.origin() + "-" + criteria.destination() + ".json");
        if (!resource.exists()) {
            return List.of();
        }
        return mapper.mapOffers(read(resource));
    }

    @Override
    public Optional<FlightOffer> getOffer(String offerId) {
        try {
            for (Resource resource : new PathMatchingResourcePatternResolver()
                    .getResources("classpath:" + BASE_PATH + "*.json")) {
                Optional<FlightOffer> found = mapper.mapOffers(read(resource)).stream()
                        .filter(offer -> offer.offerId().equals(offerId))
                        .findFirst()
                        // the sample prices are the same however many travel, so there is no count to hold to
                        .map(FlightOffer::withoutPassengerCount);
                if (found.isPresent()) {
                    return found;
                }
            }
        } catch (IOException ex) {
            throw new ProviderUnavailableException("Could not read mock flight data", ex);
        }
        return Optional.empty();
    }

    private JsonNode read(Resource resource) {
        try (InputStream in = resource.getInputStream()) {
            return objectMapper.readTree(in);
        } catch (IOException ex) {
            throw new ProviderUnavailableException("Could not read mock flight data", ex);
        }
    }
}
