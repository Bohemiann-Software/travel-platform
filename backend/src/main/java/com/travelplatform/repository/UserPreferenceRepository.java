package com.travelplatform.repository;

import com.travelplatform.entity.UserPreference;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface UserPreferenceRepository extends JpaRepository<UserPreference, Long> {

    // Lock the parent so two first-time PUTs cannot both create the same preference row.
    @Query(value = "SELECT id FROM users WHERE id = :userId AND is_active = true FOR UPDATE", nativeQuery = true)
    Optional<Long> lockActiveUser(@Param("userId") Long userId);
}
