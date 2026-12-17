package com.travelplatform.entity;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

/** One optional preference record per user, keyed by the existing user ID. */
@Entity
@Table(name = "user_preferences")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserPreference {

    @Id
    @Column(name = "user_id")
    private Long userId;

    @Column(name = "budget_level")
    private Short budgetLevel;

    @Enumerated(EnumType.STRING)
    @Column(name = "travel_style", length = 20)
    private TravelStyle travelStyle;

    @ElementCollection
    @CollectionTable(name = "preferred_cities", joinColumns = @JoinColumn(name = "user_id"))
    @Column(name = "city", length = 100, nullable = false)
    private Set<String> preferredCities = new HashSet<>();

    @ManyToMany
    @JoinTable(name = "preferred_amenities",
            joinColumns = @JoinColumn(name = "user_id"),
            inverseJoinColumns = @JoinColumn(name = "amenity_id"))
    private Set<Amenity> preferredAmenities = new HashSet<>();

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public UserPreference(Long userId) {
        this.userId = userId;
    }

    public void replace(Short budget, TravelStyle style, Set<String> cities, Set<Amenity> amenities, Instant now) {
        budgetLevel = budget;
        travelStyle = style;
        preferredCities.clear();
        preferredCities.addAll(cities);
        preferredAmenities.clear();
        preferredAmenities.addAll(amenities);
        // Edits to a join table alone also count as profile changes.
        updatedAt = now;
    }
}
