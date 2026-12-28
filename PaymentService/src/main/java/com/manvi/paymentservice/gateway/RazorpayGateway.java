package com.manvi.paymentservice.gateway;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.manvi.paymentservice.model.Payment;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;

@Component
public class RazorpayGateway {



    private final RestClient restClient;
    private final boolean hasKeys;
    private final long expiryMinutes;
    private final String callbackUrl;

    public RazorpayGateway(RestClient.Builder builder,
                           @Value("${razorpay.base-url}") String baseUrl,
                           @Value("${razorpay.key-id}") String keyId,
                           @Value("${razorpay.key-secret}") String keySecret,
                           @Value("${payment.link-expiry-minutes}") long expiryMinutes,
                           @Value("${payment.callback-url}") String callbackUrl) {
        this.restClient = builder.baseUrl(baseUrl).defaultHeaders(h -> h.setBasicAuth(keyId, keySecret)).build();
        this.hasKeys = !keyId.isBlank() && !keySecret.isBlank();
        this.expiryMinutes = expiryMinutes;
        this.callbackUrl = callbackUrl;
    }

    //  The reference is our payment id: Razorpay refuses a second link with it.
    private Map<String, Object> body(Payment payment) {
        return Map.of(
                "amount", payment.getAmount(),
                "currency", payment.getCurrency(),
                "description", payment.getDescription(),
                "reference_id", payment.getId().toString(), // payment id is set by hibernate when it was saved in database and now it is being passed as refernce_id
                "expire_by", Instant.now().plus(Duration.ofMinutes(expiryMinutes)).getEpochSecond(),
                "callback_url", callbackUrl,
                "callback_method", "get");
    }

//Stop early if the keys are not set; post the body and read the id and the short address;
// and handle two kinds of trouble: Razorpay answered with an error, or Razorpay did not answer at all.
    public GatewayLink createLink(Payment payment) {
        if (!hasKeys) {
            throw new GatewayException("RAZORPAY_KEY_ID and RAZORPAY_KEY_SECRET are not set");
        }
        try {
            return restClient.post().uri("/v1/payment_links").body(body(payment)).retrieve().body(GatewayLink.class);
        } catch (RestClientResponseException e) {
            throw new GatewayException("Razorpay answered " + e.getStatusCode().value() + ": "
                    + e.getResponseBodyAsString(), e);
        } catch (RestClientException e) {
            throw new GatewayException("Razorpay did not answer: " + e.getMessage(), e);
        }
    }

}
