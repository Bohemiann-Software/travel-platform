package com.travelplatform.repository;

import com.travelplatform.entity.Booking;
import com.travelplatform.entity.BookingItemType;
import com.travelplatform.entity.BookingStatus;
import com.travelplatform.entity.Hotel;
import com.travelplatform.entity.TravelPackage;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Repository
@RequiredArgsConstructor
public class RecommendationRepository {
    private final EntityManager em;
    private final JdbcClient db;

    public List<Hotel> hotels() {
        return em.createQuery("select h from Hotel h left join fetch h.amenities", Hotel.class).getResultList();
    }

    public List<Booking> history(long userId) {
        return em.createQuery("""
                        select b from Booking b where b.userId = :userId
                          and b.status in :statuses and b.itemType in :types order by b.id
                        """, Booking.class)
                .setParameter("userId", userId)
                .setParameter("statuses", List.of(BookingStatus.CONFIRMED, BookingStatus.COMPLETED))
                .setParameter("types", List.of(BookingItemType.HOTEL, BookingItemType.PACKAGE))
                .getResultList();
    }

    public record PackageRow(long id, String title, String destination, BigDecimal pricePerPerson,
                             String currency, int durationDays, boolean active, Long hotelId, Short discountPercent) {

        /** What a traveller pays, as on the package page. */
        public BigDecimal effectivePricePerPerson() {
            return TravelPackage.effectivePrice(pricePerPerson, discountPercent);
        }
    }

    /**
     * Retain past trips for history, but only offer packages with a free seat on a future departure. Seats are counted
     * as in PackageCapacityService: per starting flight when the package has them, otherwise per date.
     */
    public List<PackageRow> packages(LocalDate today) {
        boolean available = db.sql("""
                SELECT count(*) FROM information_schema.tables
                WHERE table_schema = current_schema AND lower(table_name) IN
                      ('packages', 'package_hotels', 'package_departures', 'package_starting_options')
                """).query(Integer.class).single() == 4;
        if (!available) {
            return List.of();
        }
        return db.sql("""
                SELECT p.id, p.title, p.destination, p.price_per_person, p.currency, p.duration_days,
                       (p.active AND (EXISTS (
                           SELECT 1 FROM package_starting_options o
                           WHERE o.package_id = p.id AND o.departure_date > :today AND o.capacity > (
                               SELECT COALESCE(SUM(b.traveler_count), 0) FROM bookings b
                               WHERE b.package_id = p.id AND b.starting_option_key = o.option_key
                                 AND b.status IN ('PENDING_PAYMENT','CONFIRMED','COMPLETED'))
                       ) OR (NOT EXISTS (SELECT 1 FROM package_starting_options o WHERE o.package_id = p.id) AND EXISTS (
                           SELECT 1 FROM package_departures d
                           WHERE d.package_id = p.id AND d.departure_date > :today AND d.capacity > (
                               SELECT COALESCE(SUM(b.traveler_count), 0) FROM bookings b
                               WHERE b.package_id = p.id AND b.service_start_date = d.departure_date
                                 AND b.status IN ('PENDING_PAYMENT','CONFIRMED','COMPLETED'))
                       )))) AS active, ph.hotel_id, p.discount_percent
                FROM packages p LEFT JOIN package_hotels ph ON ph.package_id = p.id
                """).param("today", today).query(PackageRow.class).list();
    }

    private record Popularity(long itemId, long total) {}

    /** Only count local IDs. Client-supplied display snapshots never influence the global ranking. */
    public Map<Long, Double> hotelPopularity() {
        return popularity("""
                SELECT hotel_id AS item_id, count(*) AS total FROM bookings
                WHERE item_type = 'HOTEL' AND hotel_id IS NOT NULL
                  AND status IN ('CONFIRMED','COMPLETED') GROUP BY hotel_id
                """);
    }

    public Map<Long, Double> packagePopularity() {
        return popularity("""
                SELECT package_id AS item_id, count(*) AS total FROM bookings
                WHERE item_type = 'PACKAGE' AND package_id IS NOT NULL
                  AND status IN ('CONFIRMED','COMPLETED') GROUP BY package_id
                """);
    }

    private Map<Long, Double> popularity(String query) {
        return db.sql(query).query(Popularity.class).list().stream()
                .collect(Collectors.toMap(Popularity::itemId, p -> (double) p.total()));
    }
}
