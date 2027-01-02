package com.manvi.paymentservice.gateway;

import com.manvi.paymentservice.model.Payment;
import org.springframework.http.HttpHeaders;


// What every payment gateway must be able to do for ShopNest. A new gateway is a new class that implements this.
// The service and the job know only this interface, never Razorpay or Stripe.
public interface PaymentGateway {
    // The name that is saved in the payment row and used in the address of the webhook: RAZORPAY, STRIPE.
    String name();


    // Asks the gateway for a payment link for this payment.
    GatewayLink createLink(Payment payment);

    // Asks the gateway what happened to the link of this payment. The answer is the truth.
    GatewayState fetchState(Payment payment);


    // Checks the signature of a webhook call and reads which event it is. Gives back null for an event that we do not use.
    // Throws InvalidWebhookException when the signature is wrong.
    GatewayEvent parseEvent(byte[] rawBody, HttpHeaders headers);


    // Gives money back for one payment. The key makes a repeated call safe.
    GatewayRefund refund(Payment payment, long amount, String refundKey);
}