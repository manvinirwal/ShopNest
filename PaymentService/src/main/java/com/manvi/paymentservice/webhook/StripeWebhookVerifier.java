package com.manvi.paymentservice.webhook;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

// Checks that a webhook call really comes from Stripe. The header looks like  t=1700000000,v1=3f8a...
// The signature is the HMAC SHA256 of  t + "." + raw body. And t must be recent, so an old call cannot be sent again.
@Component
public class StripeWebhookVerifier {

    // What we read from the header: the time, and every v1 signature.
    private record Header(long timestamp, List<String> signatures) {
    }

    private final byte[] secret;
    private final long toleranceSeconds;

    public StripeWebhookVerifier(@Value("${stripe.webhook-secret}") String secret,
                                 @Value("${stripe.webhook-tolerance-seconds}") long toleranceSeconds) {
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
        this.toleranceSeconds = toleranceSeconds;
    }

    // Splits  t=...,v1=...,v0=...  into the time and the v1 signatures. Other entries are not signed: we ignore them.
    // Gives back null when the header has no time or no v1 signature.
    private static Header parse(String header) {
        if (header == null) {
            return null;
        }
        Long timestamp = null;
        List<String> signatures = new ArrayList<>();
        for (String part : header.split(",")) {
            String[] pair = part.trim().split("=", 2);
            if (pair.length != 2) {
                continue;
            }
            if (pair[0].equals("t")) {
                try {
                    timestamp = Long.parseLong(pair[1]);
                } catch (NumberFormatException e) {
                    return null;
                }
            } else if (pair[0].equals("v1")) {
                signatures.add(pair[1]);
            }
        }
        return timestamp == null || signatures.isEmpty() ? null : new Header(timestamp, signatures);
    }

    // Checks the whole header against the raw body and the current time.
    public boolean matches(byte[] rawBody, String header, Instant now) {
        // No secret, or a header with no time or no v1 signature: refuse.
        Header h = secret.length == 0 ? null : parse(header);
        if (h == null) {
            return false;
        }
        // Too old or too far in the future: refuse, so a copied call cannot be sent again later.
        if (Math.abs(now.getEpochSecond() - h.timestamp()) > toleranceSeconds) {
            return false;
        }
        // Sign exactly the bytes Stripe sent: the timestamp, a dot, then the raw body.
        byte[] prefix = (h.timestamp() + ".").getBytes(StandardCharsets.US_ASCII);
        byte[] message = new byte[prefix.length + rawBody.length];
        System.arraycopy(prefix, 0, message, 0, prefix.length);
        System.arraycopy(rawBody, 0, message, prefix.length, rawBody.length);
        byte[] expected = Hmac.hex(secret, message).getBytes(StandardCharsets.UTF_8);
        // Stripe may send more than one v1 signature while a secret is being changed. One match is enough.
        // isEqual() compares in constant time, so an attacker cannot learn the signature one character at a time.
        return h.signatures().stream().anyMatch(s -> MessageDigest.isEqual(expected, s.getBytes(StandardCharsets.UTF_8)));
    }

}
