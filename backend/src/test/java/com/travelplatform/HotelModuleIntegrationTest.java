package com.travelplatform;

import com.fasterxml.jackson.databind.JsonNode;
import com.travelplatform.entity.Hotel;
import com.travelplatform.repository.HotelRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The hotels module over real HTTP (WBS-15.1, FR-58).
 *
 * Every other test in this module replaces something: the controller test
 * mocks the service, the service test stubs the provider. This one replaces
 * nothing above the provider. The request goes through the security filter
 * chain, the controller, the service, the mapper, Jackson and the exception
 * handler, exactly as it will in the demo, and only the travel provider is the
 * seeded one — which is the point, because CI cannot depend on a sandbox.
 *
 * It is written this way because the failures it is meant to catch are the
 * ones no slice test can see: a path that security forgets to open, a record
 * Jackson cannot serialise, an exception that reaches the user as a 500
 * because nothing maps it, an envelope field a page reads and the backend
 * stopped sending.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        // a search writes hotels, so it gets a database that no other test reads
        properties = "spring.datasource.url=jdbc:h2:mem:hotelmodule;DB_CLOSE_DELAY=-1;MODE=PostgreSQL")
@ActiveProfiles("test")
class HotelModuleIntegrationTest {

    private static final LocalDate CHECK_IN = LocalDate.now().plusDays(20);
    private static final LocalDate CHECK_OUT = CHECK_IN.plusDays(2);

    @Autowired
    private TestRestTemplate rest;

    @Autowired
    private HotelRepository hotels;

    private String searchUrl(String query) {
        return "/api/v1/hotels/search?city=Istanbul&countryCode=TR"
                + "&checkIn=" + CHECK_IN + "&checkOut=" + CHECK_OUT
                + "&adults=2&rooms=1&currency=EUR" + query;
    }

    private JsonNode get(String url, HttpStatus expected) {
        ResponseEntity<JsonNode> response = rest.getForEntity(url, JsonNode.class);
        assertThat(response.getStatusCode()).isEqualTo(expected);
        assertThat(response.getBody()).isNotNull();
        return response.getBody();
    }

    @Test
    @DisplayName("a guest can search without a token, and the answer has the agreed envelope")
    void searchIsPublicAndWrapped() {
        JsonNode body = get(searchUrl(""), HttpStatus.OK);

        // the envelope every page reads (API conventions, FR-56)
        assertThat(body.get("success").asBoolean()).isTrue();
        assertThat(body.get("message").asText()).isNotBlank();
        assertThat(body.hasNonNull("timestamp")).isTrue();

        JsonNode data = body.get("data");
        assertThat(data.get("content")).isNotEmpty();
        assertThat(data.get("page").asInt()).isZero();
        assertThat(data.get("totalElements").asLong()).isPositive();
        assertThat(data.get("nights").asLong()).isEqualTo(2);
        assertThat(data.get("fallbackData").asBoolean()).isFalse();

        JsonNode first = data.get("content").get(0);
        assertThat(first.get("name").asText()).isNotBlank();
        assertThat(first.get("externalId").asText()).isNotBlank();
        assertThat(first.get("offer").get("totalAmount").asDouble()).isPositive();
        // the two ratings stay in two fields, whatever the page decides to show
        assertThat(first.has("ourRating")).isTrue();
        assertThat(first.has("providerRating")).isTrue();
    }

    @Test
    @DisplayName("the hotels of a search are in the catalog of the recommendations shortly after, each one once")
    void searchFillsTheCatalog() throws InterruptedException {
        JsonNode content = null;
        for (int search = 0; search < 2; search++) {
            content = get(searchUrl(""), HttpStatus.OK).get("data").get("content");
        }

        String id = content.get(content.size() - 1).get("externalId").asText();
        Hotel stored = null;
        for (long end = System.nanoTime() + 5_000_000_000L; stored == null && System.nanoTime() < end; Thread.sleep(50)) {
            stored = hotels.findBySourceAndExternalId("MOCK", id).orElse(null);
        }
        assertThat(stored).isNotNull();
        assertThat(stored.getStars()).isNotNull();
        assertThat(stored.getPriceLevel()).isGreaterThan((short) 1);
        assertThat(hotels.findAll()).extracting(Hotel::getExternalId).doesNotHaveDuplicates();
    }

    @Test
    @DisplayName("a city search does not require a country code")
    void citySearchWorksWithoutCountryCode() {
        String url = "/api/v1/hotels/search?city=Istanbul"
                + "&checkIn=" + CHECK_IN + "&checkOut=" + CHECK_OUT
                + "&adults=2&rooms=1&currency=EUR";

        JsonNode data = get(url, HttpStatus.OK).get("data");

        assertThat(data.get("content")).isNotEmpty();
    }

    @Test
    @DisplayName("a filter really narrows the result set, end to end")
    void amenityFilterNarrowsTheResults() {
        long all = get(searchUrl(""), HttpStatus.OK).get("data").get("totalElements").asLong();
        JsonNode filtered = get(searchUrl("&amenities=SPA"), HttpStatus.OK).get("data");

        assertThat(filtered.get("totalElements").asLong()).isLessThan(all);
        filtered.get("content").forEach(hotel -> {
            assertThat(hotel.get("amenities")).isNotNull();
            boolean hasSpa = false;
            for (JsonNode code : hotel.get("amenities")) {
                hasSpa |= "SPA".equals(code.asText());
            }
            assertThat(hasSpa)
                    .as("every hotel kept by the SPA filter reports SPA")
                    .isTrue();
        });
    }

    @Test
    @DisplayName("sorting by price returns the cheapest stay first")
    void sortingIsAppliedBeforePaging() {
        JsonNode data = get(searchUrl("&sort=PRICE_ASC"), HttpStatus.OK).get("data");

        double previous = 0;
        for (JsonNode hotel : data.get("content")) {
            double total = hotel.get("offer").get("totalAmount").asDouble();
            assertThat(total).isGreaterThanOrEqualTo(previous);
            previous = total;
        }
    }

    @Test
    @DisplayName("a stay that ends before it starts is a 400 with the field named, not a 500")
    void invalidStayIsRejectedWithAFieldMessage() {
        String url = "/api/v1/hotels/search?city=Istanbul&countryCode=TR"
                + "&checkIn=" + CHECK_OUT + "&checkOut=" + CHECK_IN + "&adults=2";

        JsonNode body = get(url, HttpStatus.BAD_REQUEST);

        assertThat(body.get("success").asBoolean()).isFalse();
        assertThat(body.get("message").asText()).isNotBlank();
    }

    @Test
    @DisplayName("a query parameter of the wrong type is a 400, not a 500")
    void unparseableParameterIsRejected() {
        // this is the BindException path: 'soon' is not a date
        String url = "/api/v1/hotels/search?city=Istanbul&checkIn=soon&checkOut=" + CHECK_OUT;

        JsonNode body = get(url, HttpStatus.BAD_REQUEST);

        assertThat(body.get("success").asBoolean()).isFalse();
    }

    @Test
    @DisplayName("the detail of a stay carries its rooms cheapest first")
    void detailReturnsRoomsOverHttp() {
        JsonNode first = get(searchUrl(""), HttpStatus.OK).get("data").get("content").get(0);
        String source = first.get("source").asText();
        String externalId = first.get("externalId").asText();

        JsonNode data = get("/api/v1/hotels/offers/" + source + "/" + externalId
                + "?checkIn=" + CHECK_IN + "&checkOut=" + CHECK_OUT
                + "&adults=2&rooms=1&currency=EUR", HttpStatus.OK).get("data");

        assertThat(data.get("externalId").asText()).isEqualTo(externalId);
        assertThat(data.get("rooms")).isNotEmpty();

        double previous = 0;
        for (JsonNode room : data.get("rooms")) {
            double total = room.get("totalAmount").asDouble();
            assertThat(total).isGreaterThanOrEqualTo(previous);
            previous = total;
        }

        // the descriptive fields are always present, even when the provider has none
        assertThat(data.has("description")).isTrue();
        assertThat(data.has("images")).isTrue();
        assertThat(data.has("landmarks")).isTrue();
    }

    @Test
    @DisplayName("a hotel nobody has heard of is a 404 in the envelope, not a stack trace")
    void unknownHotelIsNotFound() {
        JsonNode body = get("/api/v1/hotels/offers/MOCK/does-not-exist"
                + "?checkIn=" + CHECK_IN + "&checkOut=" + CHECK_OUT + "&adults=2",
                HttpStatus.NOT_FOUND);

        assertThat(body.get("success").asBoolean()).isFalse();
        assertThat(body.get("message").asText()).isNotBlank();
    }

    @Test
    @DisplayName("a city with nothing in it is an empty page, not an error")
    void emptyResultIsAnEmptyPage() {
        String url = "/api/v1/hotels/search?city=Atlantis&countryCode=TR"
                + "&checkIn=" + CHECK_IN + "&checkOut=" + CHECK_OUT + "&adults=2";

        JsonNode data = get(url, HttpStatus.OK).get("data");

        assertThat(data.get("content")).isEmpty();
        assertThat(data.get("totalElements").asLong()).isZero();
    }
}
