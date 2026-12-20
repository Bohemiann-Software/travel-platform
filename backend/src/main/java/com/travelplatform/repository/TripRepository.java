package com.travelplatform.repository;

import com.travelplatform.entity.Trip;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface TripRepository extends JpaRepository<Trip, Long> {

    List<Trip> findAllByUser_EmailOrderByStartDateAscIdAsc(String email);

    Optional<Trip> findByIdAndUser_Email(Long id, String email);

    List<Trip> findAllByUser_Id(Long userId);
}
