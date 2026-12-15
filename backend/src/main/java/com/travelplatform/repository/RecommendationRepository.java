package com.travelplatform.repository;

import com.travelplatform.entity.Booking;
import com.travelplatform.entity.BookingItemType;
import com.travelplatform.entity.BookingStatus;
import com.travelplatform.entity.Hotel;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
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
                             String currency, int durationDays, boolean active, Long hotelId) {}

    /** The D-04 migration may be pending. An absent catalog must not prevent hotel recommendations. */
    public List<PackageRow> packages() {
        boolean available = db.sql("""
                SELECT count(*) FROM information_schema.tables
                WHERE table_schema = current_schema AND lower(table_name) IN ('packages', 'package_hotels')
                """).query(Integer.class).single() == 2;
        if (!available) {
            return List.of();
        }
        // Inactive packages still describe past trips. The ranker excludes them from new offers.
        return db.sql("""
                SELECT p.id, p.title, p.destination, p.price_per_person, p.currency, p.duration_days, p.active, ph.hotel_id
                FROM packages p LEFT JOIN package_hotels ph ON ph.package_id = p.id
                """).query(PackageRow.class).list();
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
