package com.manvi.paymentservice.webhook;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

// Checks that a webhook call really comes from Razorpay: the signature is the HMAC SHA256 of the raw body.
// Razorpay sends no time, so a replay is stopped by the event id, not here.
@Component
public class RazorpayWebhookVerifier {

    private final byte[] secret;

    public RazorpayWebhookVerifier(@Value("${razorpay.webhook-secret}") String secret) {
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
    }

    // Signs the raw body with our secret and checks that it is the same as the signature Razorpay sent.
    public boolean matches(byte[] rawBody, String signature) {
        if (secret.length == 0) {
            return false; // no secret is set, so nobody can be trusted
        }
        String expected = Hmac.hex(secret, rawBody);
        // isEqual() compares in constant time, so an attacker cannot learn the signature one character at a time.
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), signature.getBytes(StandardCharsets.UTF_8));
    }
}
