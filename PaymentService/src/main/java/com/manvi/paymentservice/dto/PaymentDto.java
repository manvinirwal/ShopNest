package com.manvi.paymentservice.dto;

import com.manvi.paymentservice.model.Payment;

import java.time.Instant;
import java.util.UUID;

public record PaymentDto(UUID id, String orderRef, long amount, String currency, String gateway, String status,
                         String gatewayReference, String paymentUrl, String failureReason,long refundedAmount,
                         Instant createdAt) {

    public static PaymentDto from(Payment p) {
        return new PaymentDto(p.getId(), p.getOrderRef(), p.getAmount(), p.getCurrency(), p.getGateway(),p.getStatus().name(),
                p.getGatewayReference(), p.getPaymentUrl(), p.getFailureReason(),p.getRefundedAmount(), p.getCreatedAt());
    }
}
