package com.travelplatform.entity;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embeddable;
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

    @Column(name = "duration_days", nullable = false)
    private Short durationDays;

    @Column(name = "price_per_person", nullable = false, precision = 10, scale = 2)
    private BigDecimal pricePerPerson;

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

        public PackageActivity(Long activityId, Short dayNumber) {
            this(activityId, dayNumber, 0);
        }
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
}
