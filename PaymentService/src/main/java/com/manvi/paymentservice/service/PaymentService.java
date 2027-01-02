package com.manvi.paymentservice.service;

import com.manvi.paymentservice.dto.CreatePaymentRequest;
import com.manvi.paymentservice.gateway.*;
import com.manvi.paymentservice.model.Payment;
import com.manvi.paymentservice.model.PaymentStatus;
import com.manvi.paymentservice.repository.PaymentRepo;

import com.manvi.paymentservice.webhook.WebhookEventStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Service
public class PaymentService {


    // What a webhook call did: DONE (our payment moved), SEEN_BEFORE (same event id again), IGNORED (no news for us).
    public enum EventOutcome { DONE, SEEN_BEFORE, IGNORED }

    private final PaymentRepo repo;

    // Depend on an abstraction rather than a concrete gateway.
    // Follows Dependency Inversion Principle.
    private final GatewayRegistry gateways;
    private final WebhookEventStore events;

    public PaymentService(PaymentRepo repo, GatewayRegistry gateways, WebhookEventStore events) {
        this.repo = repo;
        this.gateways = gateways;
        this.events = events;
    }


    // created = true  : A new payment was created.
    // created = false : An existing payment was returned.
    //
    // The controller can use this flag to decide between
    // 201 CREATED and 200 OK.
    public record Result(Payment payment, boolean created) {
    }


    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);


    // Retrieve a payment belonging to the authenticated user.
    // Checking userId prevents users from accessing other users' payments.
    public Payment get(String userId, UUID id) {

        return repo.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "No such payment"
                ));
    }


    // Generate a consistent description when none is provided.
    private String resolveDescription(CreatePaymentRequest request) {

        return request.description() == null
                ? "Payment for order " + request.orderRef()
                : request.description();
    }


    // Construct a new payment entity.
    // This method does not persist anything in the database.
    // The initial status is CREATED, as defined in Payment.
    private Payment newPayment(String userId,
                               String key,
                               CreatePaymentRequest request,PaymentGateway gateway) {

        Payment payment = new Payment();

        payment.setUserId(userId);

        // Store the client-supplied idempotency key.
        // The client must reuse this key when retrying the same request.
        payment.setIdempotencyKey(key);

        payment.setOrderRef(request.orderRef());
        payment.setAmount(request.amount());
        payment.setCurrency(request.currencyCode());
        payment.setGateway(gateway.name());
        payment.setDescription(resolveDescription(request));

        return payment;
    }


    // Handle repeated requests with the same idempotency key.
    // The same key is only the same payment if the order, the amount, the currency and the gateway are the same too.
    private Result repeat(Payment earlier,
                          CreatePaymentRequest request) {

        // The same idempotency key must represent the same logical payment creation request.(request are considered same only if along with idemptency key order-ref and desciprion are also same )
        //
        // Objects.equals() provides null-safe comparison.
        boolean differentRequest =
                earlier.getAmount() != request.amount()
                        || !Objects.equals(
                        earlier.getOrderRef(),
                        request.orderRef()
                )
                        || !Objects.equals(
                        earlier.getDescription(),
                        resolveDescription(request)
                )      ||  !earlier.getCurrency().equals(request.currencyCode())
                        || !earlier.getGateway().equals(request.gatewayName());

        // Reject reuse of the same key for a different request.
        if (differentRequest) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "This Idempotency-Key was already used "
                            + "for a different payment"
            );
        }

        // Return the existing payment from our database.
        // No new payment row or Razorpay link is created.
        //
        // If creation is still in progress, the existing payment
        // may have status CREATED and paymentUrl may be null.
        return new Result(earlier, false);
    }


    // Do not wrap this entire method in @Transactional.No database transaction stays open while we wait for the gateway: three short saves.
    // Assuming no enclosing transaction, repository writes execute in separate short transactions. because Spring Data JPA repository write methods already have transactional behaviour by default.

   //   More importantly, in this particular workflow, we deliberately avoid a single transaction covering the entire service method.
    // This prevents a database transaction from remaining open
    // while waiting for Razorpay's network response.
    public Result create(String userId,
                         String key,
                         CreatePaymentRequest request) {

        PaymentGateway gateway = gateways.get(request.gatewayName()); // an unknown gateway is a 400, before anything is saved

        // =========================================================
        // STEP 1: APPLICATION-LEVEL IDEMPOTENCY CHECK
        // =========================================================

        // Check whether this logical request has already been processed.
        // The idempotency key is scoped to the authenticated user.
        Optional<Payment> earlier =
                repo.findByUserIdAndIdempotencyKey(userId, key);

        if (earlier.isPresent()) {

            // Validate request consistency and return the existing payment.
            // No external gateway call is required.
            return repeat(earlier.get(), request);
        }


        // =========================================================
        // STEP 2: CREATE AND PERSIST THE LOCAL PAYMENT
        // =========================================================

        // Prepare a new payment with initial status CREATED.
        Payment payment = newPayment(userId, key, request,gateway);

        try {

            // Persist the payment BEFORE calling Razorpay.
            //
            // Hibernate generates the internal payment UUID.
            // This UUID will be sent to Razorpay as reference_id.
            //
            // saveAndFlush() forces pending SQL statements to execute,
            // allowing database constraint violations to surface.
            //
            // The database must enforce:
            // UNIQUE (user_id, idempotency_key)
            //
            // This prevents concurrent requests with the same key
            // from creating multiple payment records.
            //
            // Without an enclosing transaction, this repository
            // transaction commits before the method returns.
            payment = repo.saveAndFlush(payment);

        } catch (DataIntegrityViolationException e) {

            // =====================================================
            // CONCURRENT DUPLICATE REQUEST RECOVERY
            // =====================================================

            // Two concurrent requests may both have found
            // no existing payment during STEP 1.
            //
            // The database unique constraint allows only one
            // request to insert the payment successfully.
            //
            // Retrieve the payment created by the winning request.
            //
            // However, DataIntegrityViolationException may also
            // represent an unrelated database constraint violation.
            //
            // If no matching payment exists, rethrow the original
            // database exception instead of replacing it with
            // NoSuchElementException.
            //
            // The propagated exception can be handled by
            // GlobalExceptionHandler.

            Payment existing =
                    repo.findByUserIdAndIdempotencyKey(userId, key)
                            .orElseThrow(() -> e);

            // Return the existing payment.
            // Do not create another gateway payment link.
            return repeat(existing, request);
        }


        // =========================================================
        // STEP 3: CREATE THE EXTERNAL PAYMENT LINK
        // =========================================================

        // Only the request that successfully inserted
        // the local payment reaches this point.
        try {

            // Call the payment gateway outside the database transaction.
            //
            // Our internal payment UUID is sent as reference_id.
            // Razorpay enforces uniqueness of this reference.
            GatewayLink link = gateway.createLink(payment);

            // Store the gateway-generated payment link ID.
            // Example: plink_UHQzta8foPtiSk
            payment.setGatewayReference(link.id());

            // Store the hosted payment URL.
            // The customer opens this URL to complete the payment.
            payment.setPaymentUrl(link.url());

            // Link creation succeeded, but the customer has not
            // necessarily completed the payment.
            payment.moveTo(PaymentStatus.PENDING);

        } catch (GatewayException e) {

            // Record the gateway error for debugging and auditing.
            payment.setFailureReason(e.getMessage());

            // Current implementation treats all gateway errors as FAILED.
            //
            // TODO:
            // Distinguish definite failures from uncertain outcomes.
            //
            // A network timeout does not necessarily mean Razorpay
            // failed to create the link.
            //
            // Introduce CREATION_UNKNOWN and reconcile using
            // the internal payment UUID as reference_id.
            payment.moveTo(PaymentStatus.FAILED);

            // Persist the failure in a separate short transaction.
            repo.save(payment);

            // Propagate the gateway exception to the caller.
            // GlobalExceptionHandler can convert it to an HTTP response.
            throw e;
        }


        // =========================================================
        // STEP 4: PERSIST THE GATEWAY RESPONSE
        // =========================================================

        // Update the existing payment row with:
        // 1. Gateway-generated payment link ID
        // 2. Hosted payment URL
        // 3. PENDING status
        //
        // This executes in another short database transaction.
        Payment savedPayment = repo.save(payment);

        // true indicates that a new payment was created.
        return new Result(savedPayment, true);
    }

    // sync
    // PENDING -> reconcile
    // Ask the gateway what happened, and move our payment to match. Three things call this: the sync door,
    // the webhook, and the job. Whoever comes first, the answer is the same, because the gateway is the truth.
    public Payment sync(Payment payment) {
        if (payment.getStatus() != PaymentStatus.PENDING) {
            return payment;
        }
        GatewayState state = gateways.get(payment.getGateway()).fetchState(payment);  // GET API call
        // Nothing changed: avoid an unnecessary database update.
        if (!apply(payment, state)) {
            return payment;
        }
        //if both doors are saving exactly the same data, there is no major problem with saving twice. real pprobelm is when we have conflicting updates like in case of refunds

    //@Version ensures that only one thread can successfully update a database row based on the same version. Other threads working with that stale version are prevented from saving their changes.
        try {
            return repo.save(payment);

        } catch (ObjectOptimisticLockingFailureException e) {

            // Another writer updated the same payment concurrently.
            log.info("Payment {} was concurrently updated(i.e it was updated by some other door (webhook, job, callback)). Reloading.",
                    payment.getId());

            // Discard the stale entity and return the latest database state.
            return repo.findByIdAndUserId(payment.getId(), payment.getUserId())
                    .orElseThrow(() -> e);
        }
    }


    // Turns the gateway's state into our status. Returns true when our payment changed.
    private boolean apply(Payment payment, GatewayState state) {
        switch (state.status()) {
            case PAID -> {
                if (state.amountPaid() != payment.getAmount() || !payment.getCurrency().equalsIgnoreCase(state.currency())) {
                    log.warn("Payment {}: the gateway says {} {} paid, we expected {} {}. Not marked as paid.",
                            payment.getId(), state.amountPaid(), state.currency(), payment.getAmount(), payment.getCurrency());
                    return false;
                }
                payment.moveTo(PaymentStatus.PAID);
                payment.setGatewayPaymentId(state.paymentId());
            }
            case EXPIRED -> payment.moveTo(PaymentStatus.EXPIRED);
            case CANCELLED -> payment.moveTo(PaymentStatus.CANCELLED);
            case OPEN -> {
                return false; // nothing to change yet
            }
        }
        log.info("Payment {} moved to {}", payment.getId(), payment.getStatus());
        return true;
    }


    // Asks the gateway about the payment of an event. DONE when our payment moved, IGNORED when there was no news.
    private EventOutcome syncAfter(GatewayEvent event, Payment payment) {
        // Remember the old status so we can tell if sync() changed it.
        PaymentStatus before = payment.getStatus();
        // We only mark EXPIRED/CANCELLED after the gateway told us so in an earlier fetchState call.
        // A later webhook about that same payment can still carry new news: the gateway may have captured
        // money in a race around expiry/cancellation, or the paid event may arrive late or out of order.
        // EXPIRED and CANCELLED are final and cannot move to PAID, and sync() skips non-PENDING payments,
        // so we cannot fix it here. Warn loudly so the money can be checked and refunded if it was taken.
        if (before == PaymentStatus.EXPIRED || before == PaymentStatus.CANCELLED) {
            log.warn("Webhook event {} is about payment {}, which is already {}. If the customer paid late, this needs a refund.",
                    event.eventId(), payment.getId(), before);
        }
        return sync(payment).getStatus() != before ? EventOutcome.DONE : EventOutcome.IGNORED;
    }

    // The event is about a link or session that is not in our database. Warn, but do not make the gateway retry.
    private EventOutcome unknown(String gateway, GatewayEvent event) {
        log.warn("Webhook event {} is about {} {}, which we do not know.", event.eventId(), gateway, event.reference());
        return EventOutcome.IGNORED;
    }

    // Handles one webhook event.
    // 1. If the event id was already handled, return SEEN_BEFORE(controler returns 200).
    // 2. Find the payment by gateway and gateway reference. If we do not know it, warn and return IGNORED, controller will send  200 so gateway does not retry.
    // 3. If we know it, syncAfter asks the gateway for the latest state and moves our pending payment to match
    //    (PAID, EXPIRED, CANCELLED). It returns DONE if our status changed, IGNORED if there was no news.
    // 4. Remember the event and its raw body only after the work is done. If we crash before this,
    //    the gateway retries and the safe-to-repeat sync runs again.
    public EventOutcome handleEvent(String gateway, GatewayEvent event, String rawBody) {
        // Same event id again: we already did the work, so just say so.
        if (events.seen(gateway, event.eventId())) {
            return EventOutcome.SEEN_BEFORE;
        }
        // Find our payment by the gateway's link or session id. If we know it, ask the gateway for the truth.
        EventOutcome outcome = repo.findByGatewayAndGatewayReference(gateway, event.reference())
                .map(payment -> syncAfter(event, payment))
                .orElseGet(() -> unknown(gateway, event));
        // Save the event only after the work is done, so a crash means the gateway retries safely.
        events.remember(gateway, event, rawBody);
        return outcome;
    }
}