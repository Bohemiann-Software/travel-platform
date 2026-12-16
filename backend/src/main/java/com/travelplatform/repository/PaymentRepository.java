package com.travelplatform.repository;

import com.travelplatform.entity.Payment;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, Long> {

    /**
     * Locks the row until the transaction ends, so two callbacks for the same token (the traveler's
     * browser and a retry) are handled one after the other, never at the same time.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Payment> findByToken(String token);

    List<Payment> findByBookingId(Long bookingId);
}
