package com.travelplatform.entity;

import com.travelplatform.entity.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.HashSet;
import java.util.Set;

/**
 * Locally stored hotel record.
 *
 * Hotels live in the external provider; a row is written here only when the
 * hotel is first needed locally: on a booking, a review or a package that uses
 * it (ER v1.3, decision 2). It is identified by the provider it came from plus
 * the provider's own identifier.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "hotels")
public class Hotel extends BaseEntity {

    /** Provider the record came from, for example LITEAPI, or LOCAL. */
    @Column(name = "source", length = 30, nullable = false)
    private String source;

    @Column(name = "external_id", length = 100, nullable = false)
    private String externalId;

    @Column(name = "name", length = 200, nullable = false)
    private String name;

    @Column(name = "city", length = 100, nullable = false)
    private String city;

    @Column(name = "country", length = 100, nullable = false)
    private String country;

    @Column(name = "address", length = 300)
    private String address;

    @Column(name = "stars")
    private Short stars;

    /** 1 to 5, computed from the nightly price (ER v1.3, decision 20). */
    @Column(name = "price_level")
    private Short priceLevel;

    @Column(name = "main_photo_url", length = 500)
    private String mainPhotoUrl;

    @Column(name = "thumbnail_url", length = 500)
    private String thumbnailUrl;

    @Builder.Default
    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(
            name = "hotel_amenities",
            joinColumns = @JoinColumn(name = "hotel_id"),
            inverseJoinColumns = @JoinColumn(name = "amenity_id")
    )
    private Set<Amenity> amenities = new HashSet<>();
}
