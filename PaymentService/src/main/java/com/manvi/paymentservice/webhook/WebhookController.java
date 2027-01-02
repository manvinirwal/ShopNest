package com.manvi.paymentservice.webhook;


import com.manvi.paymentservice.exception.InvalidWebhookException;
import com.manvi.paymentservice.gateway.GatewayEvent;
import com.manvi.paymentservice.gateway.GatewayRegistry;
import com.manvi.paymentservice.gateway.PaymentGateway;
import com.manvi.paymentservice.service.PaymentService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;

// One door for every gateway: /webhooks/razorpay, /webhooks/stripe. The gateway calls it from its own server.
// There is no login token: the signature is the proof. The body is read as bytes, exactly as it came,
// because the signature is made from those exact bytes.
// 400 for a bad signature. 200 for everything else that is not our failure, so the gateway does not call again for nothing.
// If we fail ourselves (for example the gateway does not answer our question), the answer is 5xx, and the gateway calls again.
@RestController
@RequestMapping("/webhooks")
public class WebhookController {

    private final GatewayRegistry gateways;
    private final PaymentService service;

    public WebhookController(GatewayRegistry gateways, PaymentService service) {
        this.gateways = gateways;
        this.service = service;
    }

    // The gateway name in the URL picks the parser for that gateway.
    @PostMapping("/{gateway}")
    public ResponseEntity<String> receive(@PathVariable String gateway, @RequestBody byte[] rawBody,
                                          @RequestHeader HttpHeaders headers) {
        PaymentGateway paymentGateway = gateways.get(gateway);
        GatewayEvent event;
        try {
            // Check the signature and read only the event id, event type and link/session id.
            event = paymentGateway.parseEvent(rawBody, headers);
        } catch (InvalidWebhookException e) {
            // Bad signature or missing event id: 400 tells the gateway the call was refused.
            return ResponseEntity.badRequest().body(e.getMessage());
        }
        if (event == null) {
            // Signed by the gateway, but it is not a kind of event we use. Say 200 so it does not retry.
            return ResponseEntity.ok("Ignored");
        }
        // The raw body is kept as text only so we can save it for later.
        String body = new String(rawBody, StandardCharsets.UTF_8);
        // Always answer 200 after this point, even if we ignored the event, so the gateway does not send it again.
        return ResponseEntity.ok(switch (service.handleEvent(paymentGateway.name(), event, body)) {
            case DONE -> "Done"; // our payment moved to a new status
            case SEEN_BEFORE -> "Seen before"; // same event id already handled
            case IGNORED -> "Ignored"; // nothing new for us
        });
    }
}
