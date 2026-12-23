package com.travelplatform.repository;

import com.travelplatform.entity.Hotel;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface HotelRepository extends JpaRepository<Hotel, Long> {

    /** A hotel is identified by the provider it came from plus the provider's id. */
    Optional<Hotel> findBySourceAndExternalId(String source, String externalId);

    @EntityGraph(attributePaths = "amenities")
    Optional<Hotel> findWithAmenitiesById(Long id);

    @EntityGraph(attributePaths = "amenities")
    Optional<Hotel> findWithAmenitiesBySourceAndExternalId(String source, String externalId);

    @EntityGraph(attributePaths = "amenities")
    List<Hotel> findBySourceAndExternalIdIn(String source, Collection<String> externalIds);

    @EntityGraph(attributePaths = "amenities")
    List<Hotel> findAllByOrderByNameAsc();

    @Query("select distinct h.city from Hotel h")
    List<String> findCities();

    boolean existsBySourceAndExternalId(String source, String externalId);
}
