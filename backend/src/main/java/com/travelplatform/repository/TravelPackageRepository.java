package com.travelplatform.repository;

import com.travelplatform.entity.TravelPackage;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface TravelPackageRepository extends JpaRepository<TravelPackage, Long> {

    @EntityGraph(attributePaths = {"hotels", "activities"})
    List<TravelPackage> findByActiveTrueOrderByTitleAsc();

    @EntityGraph(attributePaths = {"hotels", "activities"})
    Optional<TravelPackage> findByIdAndActiveTrue(Long id);
}
