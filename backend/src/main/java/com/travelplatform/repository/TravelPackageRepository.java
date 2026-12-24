package com.travelplatform.repository;

import com.travelplatform.entity.TravelPackage;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface TravelPackageRepository extends JpaRepository<TravelPackage, Long> {

    @EntityGraph(attributePaths = {"hotels", "activities", "departures"})
    List<TravelPackage> findByActiveTrueOrderByTitleAsc();

    @EntityGraph(attributePaths = {"hotels", "activities", "departures"})
    Optional<TravelPackage> findByIdAndActiveTrue(Long id);

    @Query("select distinct p.destination from TravelPackage p where p.active = true")
    List<String> findActiveDestinations();

    /** Locks the package row until the transaction ends; used while seats are being taken. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from TravelPackage p where p.id = :id")
    Optional<TravelPackage> findByIdForUpdate(@Param("id") Long id);

    @Modifying
    @Query(value = """
            UPDATE packages p
            SET active = FALSE, updated_at = CURRENT_TIMESTAMP
            WHERE p.active = TRUE
              AND NOT EXISTS (
                  SELECT 1 FROM package_departures d
                  WHERE d.package_id = p.id AND d.departure_date > :today
              )
            """, nativeQuery = true)
    int deactivatePackagesWithoutUpcomingDepartures(@Param("today") LocalDate today);
}
