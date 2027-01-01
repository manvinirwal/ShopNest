package com.manvi.paymentservice.gateway;

import com.manvi.paymentservice.model.Payment;

public interface PaymentGateway {

    String name();

    GatewayLink createLink(Payment payment);

    GatewayState fetchState(Payment payment);
}