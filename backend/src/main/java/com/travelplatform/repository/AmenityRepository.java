package com.travelplatform.repository;

import com.travelplatform.entity.Amenity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface AmenityRepository extends JpaRepository<Amenity, Long> {

    Optional<Amenity> findByCode(String code);

    List<Amenity> findByCodeIn(Collection<String> codes);
}
