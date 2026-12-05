package com.travelplatform.entity;

import com.travelplatform.entity.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.Objects;

/**
 * Amenity from the seeded reference list (ER v1.3, glossary v1.2 section 4.6).
 * The hotels module maps the provider's amenity codes onto these codes; codes
 * with no match are ignored.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "amenities")
public class Amenity extends BaseEntity {

    /** UPPER_SNAKE_CASE code, for example WIFI or AIRPORT_SHUTTLE. */
    @Column(name = "code", length = 40, nullable = false, unique = true)
    private String code;

    @Column(name = "name", length = 100, nullable = false)
    private String name;

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Amenity other)) {
            return false;
        }
        return code != null && Objects.equals(code, other.getCode());
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(code);
    }
}
