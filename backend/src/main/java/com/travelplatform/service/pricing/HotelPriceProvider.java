package com.travelplatform.service.pricing;

import com.travelplatform.dto.request.CreateBookingRequest;
import com.travelplatform.entity.BookingItemType;
import com.travelplatform.exception.BadRequestException;
import com.travelplatform.exception.InvalidBookingStateException;
import com.travelplatform.service.HotelService;
import com.travelplatform.service.ShownPrices;
import com.travelplatform.service.gateway.model.HotelOffer;
import com.travelplatform.service.gateway.model.HotelSearchQuery;
import com.travelplatform.service.gateway.model.RoomOffer;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * A stay costs what the provider asks for that room now. The offer id of a room is short-lived, so the room is
 * found again by its name and board; the offer id only decides when the booking does not say which room it is.
 * Whether it can be cancelled also comes from the provider, because refunds are decided by it.
 */
@Component
@RequiredArgsConstructor
public class HotelPriceProvider implements PriceProvider {

    private static final int MAX_ROOMS = 9;

    private final HotelService hotelService;
    private final ShownPrices shownPrices;

    @Override
    public Set<BookingItemType> itemTypes() {
        return Set.of(BookingItemType.HOTEL);
    }

    @Override
    public Quote quote(CreateBookingRequest request) {
        Map<String, Object> snapshot = request.getSnapshotDetails() == null ? Map.of() : request.getSnapshotDetails();
        HotelSearchQuery stay = new HotelSearchQuery(null, null, request.getServiceStartDate(),
                request.getServiceEndDate(), request.getTravelerCount(), rooms(snapshot), request.getCurrency());

        String externalId = externalId(request, snapshot);

        // the price on the screen, if this server showed it lately; otherwise the provider's prices now
        List<RoomOffer> shown = bookedRoom(shownPrices.rooms(externalId, stay), request, snapshot).stream()
                .filter(room -> room.totalAmount().compareTo(request.getTotalAmount()) == 0
                        && PriceCheck.sameCurrency(request, room.currency()))
                .toList();
        List<RoomOffer> candidates = shown.isEmpty()
                ? bookedRoom(hotelService.liveRoomOffers(externalId, stay), request, snapshot)
                : shown;
        if (candidates.isEmpty()) {
            throw new InvalidBookingStateException("This room is no longer available. Search again.");
        }

        RoomOffer room = candidates.stream()
                .filter(candidate -> PriceCheck.sameCurrency(request, candidate.currency()))
                // closest to the price shown; then the rate that was picked, then the one that promises less
                .min(Comparator.comparing((RoomOffer c) -> c.totalAmount().subtract(request.getTotalAmount()).abs())
                        .thenComparing(c -> !Objects.equals(c.offerId(), request.getExternalOfferId()))
                        .thenComparing(c -> !Objects.equals(c.refundable(), snapshot.get("refundable")))
                        .thenComparing(RoomOffer::refundable))
                .orElseThrow(() -> PriceCheck.otherCurrency(candidates.get(0).currency()));

        Map<String, Object> terms = new LinkedHashMap<>();
        terms.put("refundable", room.refundable());
        terms.put("freeCancellationUntil",
                room.freeCancellationUntil() == null ? null : room.freeCancellationUntil().toString());
        return new Quote(room.totalAmount(), room.currency(), null, terms);
    }

    private static List<RoomOffer> bookedRoom(List<HotelOffer> offers, CreateBookingRequest request,
                                              Map<String, Object> snapshot) {
        return offers.stream()
                .map(HotelOffer::room)
                .filter(room -> room != null && room.totalAmount() != null && isTheBookedRoom(room, request, snapshot))
                .toList();
    }

    private static boolean isTheBookedRoom(RoomOffer room, CreateBookingRequest request, Map<String, Object> snapshot) {
        if (!(snapshot.get("roomName") instanceof String name)) {
            return Objects.equals(room.offerId(), request.getExternalOfferId());
        }
        return name.equals(room.roomName())
                && (!(snapshot.get("boardType") instanceof String board) || board.equals(String.valueOf(room.boardType())));
    }

    private static int rooms(Map<String, Object> snapshot) {
        return snapshot.get("rooms") instanceof Number number
                ? Math.max(1, Math.min(number.intValue(), MAX_ROOMS))
                : 1;
    }

    /** A stored hotel is asked for by its own id, so the price is always that hotel's. */
    private String externalId(CreateBookingRequest request, Map<String, Object> snapshot) {
        if (request.getHotelId() != null) {
            return hotelService.getStoredHotel(request.getHotelId()).getExternalId();
        }
        if (snapshot.get("externalId") instanceof String id && !id.isBlank()) {
            return id.trim();
        }
        throw new BadRequestException("A hotel booking needs the hotel it was chosen from");
    }
}
