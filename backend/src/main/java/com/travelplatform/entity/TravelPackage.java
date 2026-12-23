package com.travelplatform.entity;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "packages")
public class TravelPackage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false,
            columnDefinition = "TIMESTAMP WITH TIME ZONE")
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false,
            columnDefinition = "TIMESTAMP WITH TIME ZONE")
    private Instant updatedAt;

    @Column(name = "title", nullable = false, length = 160)
    private String title;

    @Column(name = "destination", nullable = false, length = 120)
    private String destination;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "cover_image_url", length = 500)
    private String coverImageUrl;

    @Column(name = "duration_days", nullable = false)
    private Short durationDays;

    @Column(name = "price_per_person", nullable = false, precision = 10, scale = 2)
    private BigDecimal pricePerPerson;

    @Column(name = "double_price_total", precision = 12, scale = 2)
    private BigDecimal doublePriceTotal;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "component_costs")
    private PackageCostSnapshot componentCosts;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    @Column(name = "flight_origin", length = 120)
    private String flightOrigin;

    @Column(name = "flight_destination", length = 120)
    private String flightDestination;

    @Column(name = "airline", length = 120)
    private String airline;

    @Builder.Default
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(
            name = "package_flights",
            joinColumns = @JoinColumn(name = "package_id")
    )
    @OrderColumn(name = "flight_order")
    private List<PackageFlight> flights = new ArrayList<>();

    @Builder.Default
    @Column(name = "active", nullable = false)
    private boolean active = true;

    /** The admin put this package on the opening page. */
    @Builder.Default
    @Column(name = "featured", nullable = false, columnDefinition = "BOOLEAN NOT NULL DEFAULT FALSE")
    private boolean featured = false;

    /** The percentage taken off the price (1 to 90). Null for none. */
    @Column(name = "discount_percent")
    private Short discountPercent;

    /** What one traveller pays: the price less the discount, when there is one. */
    public java.math.BigDecimal effectivePricePerPerson() {
        return effectivePrice(pricePerPerson);
    }

    public BigDecimal effectivePrice(BigDecimal price) {
        return effectivePrice(price, discountPercent);
    }

    /** The one discount rule, also for readers that do not load the entity. */
    public static BigDecimal effectivePrice(BigDecimal price, Short discountPercent) {
        if (discountPercent == null || discountPercent <= 0) {
            return price;
        }
        return price
                .multiply(java.math.BigDecimal.valueOf(100 - discountPercent))
                .divide(java.math.BigDecimal.valueOf(100), 2, java.math.RoundingMode.HALF_UP);
    }

    @Builder.Default
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(
            name = "package_departures",
            joinColumns = @JoinColumn(name = "package_id"),
            uniqueConstraints = @UniqueConstraint(
                    name = "uk_package_departures_package_date",
                    columnNames = {"package_id", "departure_date"}
            )
    )
    private Set<PackageDeparture> departures = new LinkedHashSet<>();

    @Builder.Default
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "package_starting_options", joinColumns = @JoinColumn(name = "package_id"))
    private Set<StartingOption> startingOptions = new LinkedHashSet<>();

    @Builder.Default
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(
            name = "package_hotels",
            joinColumns = @JoinColumn(name = "package_id"),
            uniqueConstraints = @UniqueConstraint(
                    name = "uk_package_hotels_package_hotel",
                    columnNames = {"package_id", "hotel_id"}
            )
    )
    private Set<PackageHotel> hotels = new LinkedHashSet<>();

    @Builder.Default
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(
            name = "package_activities",
            joinColumns = @JoinColumn(name = "package_id"),
            uniqueConstraints = @UniqueConstraint(
                    name = "uk_package_activities_package_activity",
                    columnNames = {"package_id", "activity_id"}
            )
    )
    private Set<PackageActivity> activities = new LinkedHashSet<>();

    @Builder.Default
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(
            name = "package_days",
            joinColumns = @JoinColumn(name = "package_id"),
            uniqueConstraints = @UniqueConstraint(
                    name = "uk_package_days_package_day",
                    columnNames = {"package_id", "day_number"}
            )
    )
    private Set<PackageDay> days = new LinkedHashSet<>();

    @Embeddable
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @EqualsAndHashCode
    public static class PackageHotel {

        @NotNull
        @Column(name = "hotel_id", nullable = false)
        private Long hotelId;

        @NotNull
        @Column(name = "nights", nullable = false)
        private Short nights;

        @NotNull
        @Column(name = "display_order", nullable = false)
        private Integer displayOrder;

        /** Where this stop is, set by the admin; null when it should not appear on the map. */
        @Column(name = "latitude")
        private Double latitude;

        @Column(name = "longitude")
        private Double longitude;

        /** Optional time of day for this stop; the order of the itinerary does not depend on it. */
        @Column(name = "start_time")
        private java.time.LocalTime startTime;

        /** What the admin says about this stay in this package; empty to use nothing. */
        @Column(name = "description", columnDefinition = "TEXT")
        private String description;

        /** Photo addresses, one on each line. */
        @Column(name = "photo_urls", columnDefinition = "TEXT")
        private String photoUrls;

        public PackageHotel(Long hotelId, Short nights, Integer displayOrder, Double latitude, Double longitude,
                            java.time.LocalTime startTime) {
            this(hotelId, nights, displayOrder, latitude, longitude, startTime, null, null);
        }

        public PackageHotel(Long hotelId, Short nights, Integer displayOrder) {
            this(hotelId, nights, displayOrder, null, null, null, null, null);
        }

        public PackageHotel(Long hotelId, Short nights) {
            this(hotelId, nights, 0);
        }
    }

    @Embeddable
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PackageFlight {

        @Column(name = "flight_id")
        private Long flightId;

        @Column(name = "offer_source", length = 30)
        private String source;

        @Column(name = "offer_id", length = 255)
        private String offerId;

        @Column(name = "origin", length = 120)
        private String origin;

        @Column(name = "destination", length = 120)
        private String destination;

        @Column(name = "airline", length = 120)
        private String airline;

        @Column(name = "flight_number", length = 255)
        private String flightNumber;

        @Column(name = "departure_at", length = 40)
        private String departureAt;

        @Column(name = "arrival_at", length = 40)
        private String arrivalAt;

        @Column(name = "duration_minutes")
        private Integer durationMinutes;

        @Column(name = "stops")
        private Integer stops;

        @NotNull
        @Column(name = "display_order", nullable = false)
        private Integer displayOrder;

        public PackageFlight(Long flightId, String origin, String destination, String airline) {
            this(flightId, null, null, origin, destination, airline, null, null, null, null, null, 0);
        }

        public PackageFlight(Long flightId, String origin, String destination, String airline, Integer displayOrder) {
            this(flightId, null, null, origin, destination, airline, null, null, null, null, null, displayOrder);
        }
    }

    @Embeddable
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @EqualsAndHashCode
    public static class PackageActivity {

        @NotNull
        @Column(name = "activity_id", nullable = false)
        private Long activityId;

        @NotNull
        @Column(name = "day_number", nullable = false)
        private Short dayNumber;

        @NotNull
        @Column(name = "display_order", nullable = false)
        private Integer displayOrder;

        /** Where this stop is, set by the admin; null when it should not appear on the map. */
        @Column(name = "latitude")
        private Double latitude;

        @Column(name = "longitude")
        private Double longitude;

        /** Optional time of day for this stop; the order of the itinerary does not depend on it. */
        @Column(name = "start_time")
        private java.time.LocalTime startTime;

        /** What the admin says about this activity in this package; the activity's own text is used when empty. */
        @Column(name = "description", columnDefinition = "TEXT")
        private String description;

        /** Photo addresses, one on each line. */
        @Column(name = "photo_urls", columnDefinition = "TEXT")
        private String photoUrls;

        public PackageActivity(Long activityId, Short dayNumber, Integer displayOrder, Double latitude,
                               Double longitude, java.time.LocalTime startTime) {
            this(activityId, dayNumber, displayOrder, latitude, longitude, startTime, null, null);
        }

        public PackageActivity(Long activityId, Short dayNumber, Integer displayOrder) {
            this(activityId, dayNumber, displayOrder, null, null, null, null, null);
        }

        public PackageActivity(Long activityId, Short dayNumber) {
            this(activityId, dayNumber, 0);
        }
    }

    /** What the admin writes about one day of the package. */
    @Embeddable
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @EqualsAndHashCode
    public static class PackageDay {

        @NotNull
        @Column(name = "day_number", nullable = false)
        private Short dayNumber;

        @Column(name = "title", length = 160)
        private String title;

        @Column(name = "body", columnDefinition = "TEXT")
        private String body;
    }

    @Embeddable
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @EqualsAndHashCode
    public static class PackageDeparture {

        @NotNull
        @Column(name = "departure_date", nullable = false)
        private LocalDate departureDate;

        @NotNull
        @Column(name = "capacity", nullable = false)
        private Integer capacity;
    }

    @Embeddable
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @EqualsAndHashCode
    public static class StartingOption {
        @Column(name = "option_key", nullable = false, length = 36)
        private String key;
        @Column(name = "departure_date", nullable = false)
        private LocalDate departureDate;
        @Column(name = "capacity", nullable = false)
        private Integer capacity;
        @Column(name = "price_per_person", nullable = false, precision = 10, scale = 2)
        private BigDecimal pricePerPerson;
        @Column(name = "double_price_total", precision = 12, scale = 2)
        private BigDecimal doublePriceTotal;
        @Column(name = "offer_source", nullable = false, length = 30)
        private String source;
        @Column(name = "offer_id", nullable = false, length = 255)
        private String offerId;
        @Column(name = "origin", nullable = false, length = 3)
        private String origin;
        @Column(name = "destination", nullable = false, length = 3)
        private String destination;
        @Column(name = "airline", length = 120)
        private String airline;
        @Column(name = "flight_number", length = 255)
        private String flightNumber;
        @Column(name = "departure_at", nullable = false, length = 40)
        private String departureAt;
        @Column(name = "arrival_at", length = 40)
        private String arrivalAt;
        @Column(name = "duration_minutes")
        private Integer durationMinutes;
        @Column(name = "stops")
        private Integer stops;

        @Embedded
        private ReturnFlight returnFlight;

        public StartingOption(String key, LocalDate departureDate, Integer capacity, BigDecimal pricePerPerson,
                              String source, String offerId, String origin, String destination, String airline,
                              String flightNumber, String departureAt, String arrivalAt, Integer durationMinutes,
                              Integer stops) {
            this(key, departureDate, capacity, pricePerPerson, null, source, offerId, origin, destination, airline,
                    flightNumber, departureAt, arrivalAt, durationMinutes, stops, null);
        }
    }

    @Embeddable
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @EqualsAndHashCode
    public static class ReturnFlight {
        @Column(name = "return_source", length = 30)
        private String source;
        @Column(name = "return_offer_id", length = 255)
        private String offerId;
        @Column(name = "return_origin", length = 3)
        private String origin;
        @Column(name = "return_destination", length = 3)
        private String destination;
        @Column(name = "return_airline", length = 120)
        private String airline;
        @Column(name = "return_flight_number", length = 255)
        private String flightNumber;
        @Column(name = "return_departure_at", length = 40)
        private String departureAt;
        @Column(name = "return_arrival_at", length = 40)
        private String arrivalAt;
        @Column(name = "return_duration_minutes")
        private Integer durationMinutes;
        @Column(name = "return_stops")
        private Integer stops;
    }
}
