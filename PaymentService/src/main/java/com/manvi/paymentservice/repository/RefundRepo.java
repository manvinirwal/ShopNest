package com.manvi.paymentservice.repository;

import com.manvi.paymentservice.model.Refund;
import com.manvi.paymentservice.model.RefundStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RefundRepo extends JpaRepository<Refund, UUID> {

    Optional<Refund> findByPaymentIdAndIdempotencyKey(UUID paymentId, String idempotencyKey);

    List<Refund> findByPaymentIdOrderByCreatedAt(UUID paymentId);

    // Everything that is already given back(PROCESSED) or still on its way back(PENDING ).
    // FAILED refunds are excluded, so their amount becomes refundable again.
    @Query("""
            select coalesce(sum(r.amount), 0)
            from Refund r
            where r.paymentId = :paymentId and r.status <> :failed
            """)
    long sumReservedAmount(@Param("paymentId") UUID paymentId, @Param("failed") RefundStatus failed);
}