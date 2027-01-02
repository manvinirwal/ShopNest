package com.manvi.paymentservice.gateway;

import com.manvi.paymentservice.model.RefundStatus;

// The refund that a gateway made: its id, and its status in our words.
public record GatewayRefund(String id, RefundStatus status) {
}