package com.manvi.paymentservice.gateway;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.manvi.paymentservice.dto.WebhookPayload;
import com.manvi.paymentservice.exception.InvalidWebhookException;
import com.manvi.paymentservice.model.Payment;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import com.manvi.paymentservice.model.RefundStatus;
import com.manvi.paymentservice.webhook.RazorpayWebhookVerifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.json.JsonMapper;

@Component
public class RazorpayGateway implements  PaymentGateway {



    // Razorpay-specific response for payment link creation.
    private record CreatedLink(
            String id,
            @JsonProperty("short_url") String shortUrl
    ) {}

    // Razorpay-specific response for fetching payment link details.
    private record LinkAnswer(
            String status,
            long amount,
            String currency,
            @JsonProperty("amount_paid") long amountPaid,
            List<LinkPayment> payments
    ) {}

    // Individual payment associated with a payment link.
    private record LinkPayment(
            @JsonProperty("payment_id") String paymentId,
            String status
    ) {}


    // The refund that Razorpay made: its id (rfnd_...) and its status: pending, processed or failed.
    private record RazorpayRefund(String id, String status) {
    }

    private final RestClient restClient;
    private final boolean hasKeys;
    private final long expiryMinutes;
    private final String callbackUrl;
    private final RazorpayWebhookVerifier verifier;
    private final JsonMapper jsonMapper;

    public RazorpayGateway(
            RestClient.Builder builder,
            @Value("${razorpay.base-url}") String baseUrl,
            @Value("${razorpay.key-id}") String keyId,
            @Value("${razorpay.key-secret}") String keySecret,
            @Value("${payment.link-expiry-minutes}") long expiryMinutes,
            @Value("${payment.callback-url}") String callbackUrl,
            RazorpayWebhookVerifier verifier,
            JsonMapper jsonMapper) {

        this.restClient = builder
                .baseUrl(baseUrl)
                .defaultHeaders(h -> h.setBasicAuth(keyId, keySecret))
                .build();

        this.hasKeys = !keyId.isBlank() && !keySecret.isBlank();
        this.expiryMinutes = expiryMinutes;
        this.callbackUrl = callbackUrl;
        this.verifier = verifier;
        this.jsonMapper = jsonMapper;
    }

    // Prepare the request body for payment link creation.
    private Map<String, Object> body(Payment payment) {

        return Map.of(
                "amount", payment.getAmount(),
                "currency", payment.getCurrency(),
                "description", payment.getDescription(),

                // Our internal payment ID is the merchant reference.
                "reference_id", payment.getId().toString(),

                "expire_by", Instant.now()
                        .plus(Duration.ofMinutes(expiryMinutes))
                        .getEpochSecond(),

                "callback_url", callbackUrl,
                "callback_method", "get"
        );
    }

    // Common wrapper for all Razorpay HTTP operations.
    // Centralizes credential validation and exception handling.ow these will be repeadted in createlink and fetch state methods
    private <T> T call(Supplier<T> request) {

        if (!hasKeys) {
            throw new GatewayException(
                    "RAZORPAY_KEY_ID and RAZORPAY_KEY_SECRET are not set"
            );
        }

        try {

            // Execute the supplied HTTP operation.
            T response = request.get();

            if (response == null) {
                throw new GatewayException(
                        "Razorpay returned an empty response"
                );
            }

            return response;

        } catch (RestClientResponseException e) {

            // Razorpay returned an HTTP error response.
            throw new GatewayException(
                    "Razorpay answered "
                            + e.getStatusCode().value()
                            + ": "
                            + e.getResponseBodyAsString(),
                    e
            );

        } catch (RestClientException e) {

            // Network, timeout or response-processing failure.
            throw new GatewayException(
                    "Razorpay request failed: " + e.getMessage(),
                    e
            );
        }
    }

    @Override
    public String name() {
        return "RAZORPAY";
    }

    // POST /v1/payment_links
    // Create a new payment link.
    @Override
    public GatewayLink createLink(Payment payment) {

        CreatedLink link = call(() -> restClient
                .post()
                .uri("/v1/payment_links")
                .body(body(payment))
                .retrieve()
                .body(CreatedLink.class));

        // Validate the response before returning it.
        if (link.id() == null || link.id().isBlank()
                || link.shortUrl() == null || link.shortUrl().isBlank()) {

            throw new GatewayException(
                    "Razorpay returned an incomplete payment link"
            );
        }

        // Convert provider-specific response into our internal model.
        return new GatewayLink(link.id(), link.shortUrl());
    }

    // GET /v1/payment_links/{id}
    // Fetch the current payment link status directly from Razorpay.
    @Override
    public GatewayState fetchState(Payment payment) {

        LinkAnswer answer = call(() -> restClient
                .get()
                .uri(
                        "/v1/payment_links/{id}",
                        payment.getGatewayReference()
                )
                .retrieve()
                .body(LinkAnswer.class));

        // Find a captured payment associated with this link.
        //Currently, our implementation does not fully handle multiple payments associated with the same payment link.
        // It reads the overall amount paid but extracts only one captured payment ID.
        /*
        We are not enabling partial payments. Razorpay Payment Links normally have partial payments disabled by default.

      We can make this intention explicit by adding:  "accept_partial", false in LinkCreatio body

    Therefore, our intended business model is one successful full payment per payment link.Multiple payment attempts should not be confused with multiple successful payments.
    here we are capturing first sussful paymnet and that will eithe be complete paymnet or stutus will be OPEN
        * */
        String paymentId = answer.payments() == null
                ? null
                : answer.payments()
                .stream()
                .filter(p -> "captured".equals(p.status()))
                .map(LinkPayment::paymentId)
                .filter(id -> id != null && !id.isBlank())
                .findFirst()
                .orElse(null);

        return new GatewayState(
                statusOf(answer),
                answer.amountPaid(),
                answer.currency(),
                paymentId
        );
    }

    // Translate Razorpay-specific statuses into our internal statuses.
    private static GatewayStatus statusOf(LinkAnswer answer) {

        if (answer.status() == null) {
            throw new GatewayException(
                    "Razorpay returned no payment link status"
            );
        }

        return switch (answer.status()) {

            case "paid" -> GatewayStatus.PAID;

            case "expired" -> GatewayStatus.EXPIRED;

            case "cancelled" -> GatewayStatus.CANCELLED;

            case "created", "partially_paid" -> GatewayStatus.OPEN;

            default -> throw new GatewayException(
                    "Unknown Razorpay payment link status: "
                            + answer.status()
            );
        };
    }




    // The signature is checked first. Then we read only which event it is, and which link it is about.
    @Override
    public GatewayEvent parseEvent(byte[] rawBody, HttpHeaders headers) {
        // Wrong or missing signature: refuse the call.
        String signature = headers.getFirst("X-Razorpay-Signature");
        if (signature == null || !verifier.matches(rawBody, signature)) {
            throw new InvalidWebhookException("Bad signature");
        }
        // Razorpay sends the event id in a header. We need it to stop the same event from being handled twice.
        String eventId = headers.getFirst("x-razorpay-event-id");
        if (eventId == null || eventId.isBlank()) {
            throw new InvalidWebhookException("The call has no event id");
        }
        WebhookPayload payload;
        try {
            // Read only the event name and the payment link id from the body.
            payload = jsonMapper.readValue(rawBody, WebhookPayload.class);
        } catch (RuntimeException e) {
            return null; // signed by Razorpay, but not a body that we understand: not for us
        }
        if (payload == null || payload.event() == null || payload.event().isBlank()) {
            return null; // signed by Razorpay, but it does not say which event it is: not for us
        }
        // An event about something other than a payment link (for example a refund) is ignored.
        return payload.linkId() == null ? null : new GatewayEvent(eventId, payload.event(), payload.linkId());
    }


    // Gives money back for one payment. The amount is in paise. The receipt is our own id of the refund.
    // like in case of payment we pass our payment id as referece_key in razorpay request which prevents duplicate call here we pass refund id as receipt
    @Override
    public GatewayRefund refund(Payment payment, long amount, String refundKey) {
        RazorpayRefund refund = call(() -> restClient.post().uri("/v1/payments/{id}/refund", payment.getGatewayPaymentId())
                .body(Map.of("amount", amount, "receipt", refundKey)).retrieve().body(RazorpayRefund.class));
        return new GatewayRefund(refund.id(), switch (refund.status()) {
            case "processed" -> RefundStatus.PROCESSED;
            case "failed" -> RefundStatus.FAILED;
            default -> RefundStatus.PENDING;
        });
    }
}