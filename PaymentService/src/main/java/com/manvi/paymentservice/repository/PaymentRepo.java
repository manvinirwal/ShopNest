package com.manvi.paymentservice.repository;

import com.manvi.paymentservice.model.Payment;
import com.manvi.paymentservice.model.PaymentStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentRepo extends JpaRepository<Payment, UUID> {

    Optional<Payment> findByUserIdAndIdempotencyKey(String userId, String idempotencyKey);

    // Somebody else's payment is "not found", not "forbidden".
    Optional<Payment> findByIdAndUserId(UUID id, String userId);

    // Locks the payment row until the surrounding transaction ends, so two refunds
    // for the same payment cannot both pass the remaining-amount check.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payment p where p.id = :id and p.userId = :userId")
    Optional<Payment> findByIdAndUserIdForUpdate(@Param("id") UUID id, @Param("userId") String userId);


    // The payments that wait too long for news. The job asks the gateway about these.
    List<Payment> findByStatusAndCreatedAtBefore(PaymentStatus status, Instant cutoff);

    // The webhook tells us the gateway's id of the link or the session.
    Optional<Payment> findByGatewayAndGatewayReference(String gateway, String gatewayReference);
}
