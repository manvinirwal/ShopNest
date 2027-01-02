package com.manvi.paymentservice.webhook;

import com.manvi.paymentservice.gateway.GatewayEvent;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

// The webhook events that we have handled. The raw body is kept too: to look at it later, or to play it again.
// We write the event AFTER the work is done. If we crash in between, the gateway sends the event again, and we do
// the work again. That is safe, because asking the gateway (sync) can be repeated.
@Component
public class WebhookEventStore {

    private final JdbcClient jdbc;

    public WebhookEventStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    // True when we have already handled this event from this gateway.
    public boolean seen(String gateway, String eventId) {
        return jdbc.sql("SELECT COUNT(*) FROM webhook_event WHERE gateway = :gateway AND event_id = :id")
                .param("gateway", gateway).param("id", eventId).query(Long.class).single() > 0;
    }

    // Saves the event id, its name and the exact body. Called only after the work is done.
    public void remember(String gateway, GatewayEvent event, String rawBody) {
        // INSERT IGNORE: two copies of the same event at the same moment are stored once.
        jdbc.sql("INSERT IGNORE INTO webhook_event (gateway, event_id, event_name, payload, received_at) "
                        + "VALUES (:gateway, :id, :name, :payload, NOW(6))")
                .param("gateway", gateway).param("id", event.eventId()).param("name", event.type())
                .param("payload", rawBody).update();
    }
}