package com.travelplatform.repository;

import com.travelplatform.entity.Payment;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, Long> {

    /**
     * The rows of one checkout, one per booking paid on it, oldest first.
     * Locks them until the transaction ends, so two callbacks for the same token (the traveler's
     * browser and a retry) are handled one after the other, never at the same time.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payment p where p.token = :token order by p.id")
    List<Payment> findAllByToken(@Param("token") String token);

    List<Payment> findByBookingId(Long bookingId);

    /** Locks the row until the transaction ends, so a refund is claimed by one caller only. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payment p where p.id = :id")
    Optional<Payment> findByIdForUpdate(@Param("id") Long id);
}
