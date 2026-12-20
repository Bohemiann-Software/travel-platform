package com.travelplatform.repository;

import com.travelplatform.entity.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    /** Finds accounts by part of the name or the email address, ignoring case. */
    @Query("""
            select u from User u
             where lower(u.firstName) like lower(concat('%', :term, '%'))
                or lower(u.lastName) like lower(concat('%', :term, '%'))
                or lower(concat(u.firstName, ' ', u.lastName)) like lower(concat('%', :term, '%'))
                or lower(u.email) like lower(concat('%', :term, '%'))
            """)
    Page<User> search(@Param("term") String term, Pageable pageable);
}
