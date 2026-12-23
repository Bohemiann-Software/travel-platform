package com.travelplatform.entity;

import com.travelplatform.entity.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

/**
 * Locally stored hotel record.
 *
 * Hotels live in the external provider. A row is written here when the hotel
 * is shown on a search page, so the recommendations have hotels to rank, or
 * when a booking or a package uses it (ER v1.4, section 7). It is identified by the provider it came from plus
 * the provider's own identifier.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(
        name = "hotels",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_hotels_source_external_id",
                columnNames = {"source", "external_id"}
        )
)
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
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "hotel_amenities",
            joinColumns = @JoinColumn(name = "hotel_id"),
            inverseJoinColumns = @JoinColumn(name = "amenity_id")
    )
    private Set<Amenity> amenities = new HashSet<>();

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Hotel other)) {
            return false;
        }
        return source != null
                && externalId != null
                && Objects.equals(source, other.getSource())
                && Objects.equals(externalId, other.getExternalId());
    }

    @Override
    public int hashCode() {
        return Objects.hash(source, externalId);
    }
}
