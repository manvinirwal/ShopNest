package com.manvi.paymentservice.webhook;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.security.GeneralSecurityException;
import java.util.HexFormat;

// HMAC SHA256 of a message with a secret, as lower-case hex. Both gateways sign their webhooks with this.
final class Hmac {

    private Hmac() {
    }

    // Signs the message with the secret and gives the result as lower-case hex.
    static String hex(byte[] secret, byte[] message) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            // The gateway sends its signature as lower-case hex too, so we can compare the two as text.
            return HexFormat.of().formatHex(mac.doFinal(message));
        } catch (GeneralSecurityException e) {
            // HMAC SHA256 is built into Java, so this should never happen.
            throw new IllegalStateException(e);
        }
    }
}
