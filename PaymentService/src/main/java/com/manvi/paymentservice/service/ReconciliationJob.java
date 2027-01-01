package com.manvi.paymentservice.service;


import com.manvi.paymentservice.model.Payment;
import com.manvi.paymentservice.model.PaymentStatus;
import com.manvi.paymentservice.repository.PaymentRepo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

// Every few minutes: ask the gateway about the payments that wait too long. A lost webhook is found here.
@Component
public class ReconciliationJob {

    private static final Logger log = LoggerFactory.getLogger(ReconciliationJob.class);

    private final PaymentRepo repo;
    private final PaymentService service;
    private final long minAgeMinutes;

    public ReconciliationJob(PaymentRepo repo, PaymentService service,
                             @Value("${payment.reconcile.min-age-minutes}") long minAgeMinutes) {
        this.repo = repo;
        this.service = service;
        this.minAgeMinutes = minAgeMinutes;
    }

    @Scheduled(fixedDelayString = "${payment.reconcile.interval}")
    public void run() {
        List<Payment> waiting = repo.findByStatusAndCreatedAtBefore(PaymentStatus.PENDING,
                Instant.now().minus(Duration.ofMinutes(minAgeMinutes)));
        for (Payment payment : waiting) {
            try {
                service.sync(payment);
            } catch (RuntimeException e) {
                // //  we  will gracefully handle exception here we don’t throw any error -> so that next payment could be synced-we just logged warning that can be handle in next
                // round or manually later on
                log.warn("Could not check payment {}: {}", payment.getId(), e.getMessage());
            }
        }
        if (!waiting.isEmpty()) {
            log.info("Reconciliation: asked the gateway about {} waiting payments", waiting.size());
        }
    }

}