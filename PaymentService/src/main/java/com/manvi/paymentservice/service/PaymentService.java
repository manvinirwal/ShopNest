package com.manvi.paymentservice.service;

import com.manvi.paymentservice.dto.CreatePaymentRequest;
import com.manvi.paymentservice.gateway.GatewayException;
import com.manvi.paymentservice.gateway.GatewayLink;
import com.manvi.paymentservice.gateway.RazorpayGateway;
import com.manvi.paymentservice.model.Payment;
import com.manvi.paymentservice.model.PaymentStatus;
import com.manvi.paymentservice.repository.PaymentRepo;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Service
public class PaymentService {

    private final PaymentRepo repo;

    // Depend on an abstraction rather than a concrete gateway.
    // Follows Dependency Inversion Principle.
    private final RazorpayGateway gateway;

    public PaymentService(PaymentRepo repo, RazorpayGateway gateway) {
        this.repo = repo;
        this.gateway = gateway;
    }


    // created = true  : A new payment was created.
    // created = false : An existing payment was returned.
    //
    // The controller can use this flag to decide between
    // 201 CREATED and 200 OK.
    public record Result(Payment payment, boolean created) {
    }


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
                               CreatePaymentRequest request) {

        Payment payment = new Payment();

        payment.setUserId(userId);

        // Store the client-supplied idempotency key.
        // The client must reuse this key when retrying the same request.
        payment.setIdempotencyKey(key);

        payment.setOrderRef(request.orderRef());
        payment.setAmount(request.amount());
        payment.setCurrency("INR");
        payment.setDescription(resolveDescription(request));

        return payment;
    }


    // Handle repeated requests with the same idempotency key.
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
                );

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


    // Do not wrap this entire method in @Transactional.
    //
    // Assuming no enclosing transaction, repository writes execute in separate short transactions. because Spring Data JPA repository write methods already have transactional behaviour by default.

   //   More importantly, in this particular workflow, we deliberately avoid a single transaction covering the entire service method.
    // This prevents a database transaction from remaining open
    // while waiting for Razorpay's network response.
    public Result create(String userId,
                         String key,
                         CreatePaymentRequest request) {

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
        Payment payment = newPayment(userId, key, request);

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
}