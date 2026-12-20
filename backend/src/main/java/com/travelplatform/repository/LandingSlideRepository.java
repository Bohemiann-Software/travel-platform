package com.travelplatform.repository;

import com.travelplatform.entity.LandingSlide;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LandingSlideRepository extends JpaRepository<LandingSlide, Long> {

    List<LandingSlide> findByActiveTrueOrderByDisplayOrderAscIdAsc();

    List<LandingSlide> findAllByOrderByDisplayOrderAscIdAsc();
}
