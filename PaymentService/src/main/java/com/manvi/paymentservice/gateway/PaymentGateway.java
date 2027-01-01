package com.manvi.paymentservice.gateway;

import com.manvi.paymentservice.model.Payment;
import org.springframework.http.HttpHeaders;

public interface PaymentGateway {

    String name();

    GatewayLink createLink(Payment payment);

    GatewayState fetchState(Payment payment);


    // The signature is checked first. Then we read only the event, and the id of the session that it is about.
    GatewayEvent parseEvent(byte[] rawBody, HttpHeaders headers);
}