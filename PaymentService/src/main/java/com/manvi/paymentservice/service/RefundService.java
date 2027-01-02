package com.manvi.paymentservice.service;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import com.manvi.paymentservice.dto.RefundRequest;
import com.manvi.paymentservice.gateway.GatewayException;
import com.manvi.paymentservice.gateway.GatewayRefund;
import com.manvi.paymentservice.gateway.GatewayRegistry;
import com.manvi.paymentservice.model.Payment;
import com.manvi.paymentservice.model.PaymentStatus;
import com.manvi.paymentservice.model.Refund;
import com.manvi.paymentservice.model.RefundStatus;
import com.manvi.paymentservice.repository.PaymentRepo;
import com.manvi.paymentservice.repository.RefundRepo;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

/**
 * Handles refunds for a payment.
 *
 * A refund happens in a few short database steps. We never keep one transaction open around the
 * gateway call:
 * 1. Lock the payment row, check how much is still left to refund, and insert a PENDING refund row.
 * 2. Call the gateway while no database transaction or row lock is open.
 * 3. Save the gateway's answer on the refund row.
 * 4. Update the payment total and status (book the refund).
 *
 * We use two kinds of locking:
 *
 * Pessimistic lock on the payment row for the check-and-insert step:
 * The remaining amount is calculated from refund rows. PENDING and PROCESSED refunds count, and
 * FAILED refunds do not. Without a lock, two refund requests for the same payment could both read
 * the same old total and both pass the check. Locking the payment row makes those requests wait
 * for each other during this short step. The lock is released before the gateway is called.
 *
 * Optimistic lock on Payment through its @Version field for the book() update:
 * book() reads refundedAmount, adds the new amount, and saves it back. If two refunds finish at
 * the same time, one update fails with ObjectOptimisticLockingFailureException instead of
 * overwriting the other. It then reloads the payment and adds its amount to the fresh total, so
 * no refund is lost max 3 attempt is possible.
 */
@Service
public class RefundService {

    /**
     * Result of a refund request.
     * refund: the refund row, either newly created or the earlier one for the same key.
     * created: true for a new refund, false when the same Idempotency-Key came again.
     */
    public record Result(Refund refund, boolean created) {
    }

    /**
     * What the short reservation transaction produced.
     * It is either a newly inserted PENDING refund, or an earlier refund that already used the
     * same idempotency key while this request was waiting for the payment lock.
     */
    private record Reservation(Refund refund, boolean created) {
    }

    private final PaymentService payments;
    private final PaymentRepo paymentRepo;
    private final RefundRepo refunds;
    private final GatewayRegistry gateways;
    private final TransactionTemplate transactions;

    public RefundService(PaymentService payments, PaymentRepo paymentRepo, RefundRepo refunds, GatewayRegistry gateways,
                         PlatformTransactionManager transactionManager) {
        this.payments = payments;
        this.paymentRepo = paymentRepo;
        this.refunds = refunds;
        this.gateways = gateways;
        this.transactions = new TransactionTemplate(transactionManager);
    }

    /**
     * Lists all refunds for a payment, oldest first.
     * It calls payments.get first to check that the payment belongs to this user. Another user's
     * payment is reported as 404, and its refunds are not shown.
     */
    public List<Refund> list(String userId, UUID paymentId) {
        payments.get(userId, paymentId); // somebody else's payment is a 404
        return refunds.findByPaymentIdOrderByCreatedAt(paymentId);
    }

    /**
     * Creates and processes one refund. Repeating the same Idempotency-Key does not refund twice.
     *
     * Steps:
     * 1. Check that the payment belongs to this user. If a refund with the same key already exists,
     *    return it through repeat().
     * 2. Run reserve() in one short transaction: lock the payment, check the key again, check that
     *    enough money is left, and insert a PENDING refund row.
     * 3. Call the gateway with the refund row's id as the gateway idempotency key. No database
     *    transaction or payment lock is open during this network call.
    4. Save the gateway answer on the refund row.
    5. If the refund is not FAILED, call book() to update the payment summary.
     *
     * Gateway errors:
     * - A clear "no" from the gateway (outcomeUnknown() is false) marks the refund FAILED. A
     *   FAILED row is not counted by check(), so that amount can be refunded again later.
     * - If we do not know what happened (outcomeUnknown() is true), the refund stays PENDING.
     *   check() still counts PENDING as reserved, which is safer than assuming the money did not
     *   move. The gateway has our idempotency key, so trying again with the same key is safe
     *   (for example, the same Stripe Idempotency-Key).
     *
     * The refund row is inserted before the gateway call because it is our local record of the
     * attempt. It also has the unique (payment_id, idempotency_key) constraint. If two requests
     * with the same key race, the database constraint or the re-check under the payment lock makes
     * sure only one refund row and one gateway refund exist.
     */
    public Result refund(String userId, UUID paymentId, String key, RefundRequest request) {
        Payment payment = payments.get(userId, paymentId);
        Optional<Refund> earlier = refunds.findByPaymentIdAndIdempotencyKey(paymentId, key);
        if (earlier.isPresent()) {
            return repeat(earlier.get(), request);
        }

        /*
         * Check and insert in one short transaction.
         *
         * Before, check() read payment.refundedAmount and the refund row was inserted later in a
         * separate transaction. Two requests at the same time could both pass the same old check
         * and together refund more than the payment amount. Now the payment row is locked while
         * the remaining amount is calculated from the refund table and the new PENDING row is
         * inserted. Refunds for the same payment therefore wait for each other and cannot
         * over-refund.
         */
        Reservation reservation;
        try {
            reservation = Objects.requireNonNull(transactions.execute(status ->
                    reserve(userId, paymentId, key, request.amount())));
        } catch (DataIntegrityViolationException e) {
            // Safety fallback: the unique (payment_id, idempotency_key) constraint fired.
            return repeat(refunds.findByPaymentIdAndIdempotencyKey(paymentId, key).orElseThrow(), request);
        }
        if (!reservation.created()) {
            // Another request with the same key finished while we waited for the payment lock.
            return repeat(reservation.refund(), request);
        }
        Refund refund = reservation.refund();

        GatewayRefund answer;
        try {
            answer = gateways.get(payment.getGateway()).refund(payment, request.amount(), refund.getId().toString());
        } catch (GatewayException e) {
            /*
             * No answer means we do not know what happened. The refund stays PENDING and a person
             * looks at it. A clear "no" becomes a FAILED refund, which frees the reserved amount
             * for a later request. The gateway got our key, so asking again with the same key is
             * safe (Stripe: the same Idempotency-Key).
             */
            refund.setFailureReason(e.getMessage());
            if (!e.outcomeUnknown()) {
                refund.setStatus(RefundStatus.FAILED);
            }
            refunds.save(refund);
            throw e;
        }
        refund.setGatewayRefundId(answer.id());
        refund.setStatus(answer.status());
        refund = refunds.save(refund);
        if (refund.getStatus() != RefundStatus.FAILED) {
            book(paymentId, request.amount());
        }
        return new Result(refund, true);
    }

    /**
     * Checks the refund and inserts the PENDING refund row in one short transaction.
     *
     * This runs inside the transaction created by refund() through TransactionTemplate.
     * findByIdAndUserIdForUpdate runs SELECT ... FOR UPDATE on the payment row. That lock makes
     * "read the remaining amount, check it, insert the refund" one atomic step for all refund
     * requests on the same payment. The lock is not held during the gateway call.
     *
     * After taking the lock we check the idempotency key again, because another request with the
     * same key may have finished while we were waiting for the lock. Then we sum all refund rows
     * except FAILED:
     * - PENDING counts because the money may already be on its way back, and an unknown gateway
     *   result stays PENDING.
     * - PROCESSED counts because the money went back.
     * - FAILED does not count, so that amount can be tried again.
     *
     * Why a pessimistic lock here instead of optimistic retry? The lock is held only for this very
     * small database step, never during the gateway network call, and it also covers inserting the
     * refund row. Without it, two requests could both check the same totals before either row is
     * inserted.
     */
    private Reservation reserve(String userId, UUID paymentId, String key, long amount) {
        Payment payment = paymentRepo.findByIdAndUserIdForUpdate(paymentId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No such payment"));

        // A request with the same key may have won while we were waiting for the lock.
        Optional<Refund> earlier = refunds.findByPaymentIdAndIdempotencyKey(paymentId, key);
        if (earlier.isPresent()) {
            return new Reservation(earlier.get(), false);
        }

        long reserved = refunds.sumReservedAmount(paymentId, RefundStatus.FAILED);
        check(payment, reserved, amount);

        Refund refund = new Refund();
        refund.setPaymentId(paymentId);
        refund.setIdempotencyKey(key);
        refund.setAmount(amount);
        refund = refunds.saveAndFlush(refund);
        return new Reservation(refund, true);
    }

    /**
     * Handles a repeated Idempotency-Key.
     * The same key means the same refund only if the amount is also the same. If the amount is
     * different, the caller reused the key for another request and gets 409 CONFLICT. If the
     * amount matches, the earlier refund is returned with created = false and no gateway call is
     * made.
     */
    private Result repeat(Refund earlier, RefundRequest request) {
        if (earlier.getAmount() != request.amount()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This Idempotency-Key was already used for a different refund");
        }
        return new Result(earlier, false);
    }

    /**
     * Checks whether this refund is allowed.
     * Only a payment in PAID or PARTIALLY_REFUNDED can be refunded. The remaining amount is
     * payment.amount - reserved, where reserved is the sum of all refund rows that are not
     * FAILED (see reserve()). This must be called while the payment row is locked. Otherwise,
     * concurrent refunds could pass the check against the same old total.
     */
    private void check(Payment payment, long reserved, long amount) {
        if (payment.getStatus() != PaymentStatus.PAID && payment.getStatus() != PaymentStatus.PARTIALLY_REFUNDED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Only a paid payment can be refunded. This one is " + payment.getStatus());
        }
        long left = payment.getAmount() - reserved;
        if (amount > left) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only " + left + " is left to refund");
        }
    }

    /**
     * Books a successful or ongoing refund into the payment summary. It increases
     * payment.refundedAmount by amount and moves the payment to PARTIALLY_REFUNDED or REFUNDED.
     *
     * This is separate from check(). check() already reserved the amount through the refund row,
     * so even if book() fails, the next refund cannot over-refund the payment. book() keeps the
     * summary fields on the payment correct for readers.
     *
     * book() reads refundedAmount, adds the new amount, and saves it back. That can race with
     * another refund finishing at the same time. Payment has @Version, so JPA optimistic locking
     * rejects a save based on stale data with ObjectOptimisticLockingFailureException instead of
     * silently overwriting the other refund's addition. The loop catches that exception, reloads
     * the payment with its fresh refundedAmount and version, adds this refund's amount again, and
     * retries.
     *
     * Optimistic locking fits here because this update is short, happens after the gateway call,
     * and no transaction is open during the gateway call. Three attempts are allowed for
     * temporary contention. If the third attempt also loses, the exception is thrown and the API
     * returns 409. At that point the gateway may already have refunded the money and the refund
     * row records it. The payment summary can stay stale if 3 ateempts not able to modfy it until repaired, but check() still uses
     * the refund table, so it still prevents over-refunding.
     *  If book() fails all 3 optimistic-lock attempts, the database is left in a split state:
     *
     *      - The refund row is correct: it was already saved with the gateway refund id and status (PENDING or PROCESSED).
     *      - The payment row is stale: refunded_amount was never increased, and status may still be PAID instead of PARTIALLY_REFUNDED/REFUNDED.
     *      - The exception is rethrown, so the API returns 409 even though the gateway refund already happened.
     *
     *      Repeating the request with the same Idempotency-Key also does not repair it: repeat() finds the earlier refund row and returns it without calling book() again.
     *
     *      There is no repair job today:
     *      - ReconciliationJob only looks at payments in PENDING status and calls PaymentService.sync(). It never touches refunds or PAID/PARTIALLY_REFUNDED payments.
     *      - The webhook code has no refund reconciliation path either.
     *      - Nothing else reads the refund table and writes refunded_amount back to payment.
     *
     *A proper long-term fix would be a reconciliation job that recomputes refunded_amount/status from non-FAILED refund rows,
     *      or a retryable repair step that doesn't depend on the client resending the key.
     *
     */
    private void book(UUID paymentId, long amount) {
        for (int attempt = 1; ; attempt++) {
            try {
                Payment payment = paymentRepo.findById(paymentId).orElseThrow();
                payment.setRefundedAmount(payment.getRefundedAmount() + amount);
                if (payment.getRefundedAmount() == payment.getAmount()) {
                    payment.moveTo(PaymentStatus.REFUNDED);
                } else if (payment.getStatus() == PaymentStatus.PAID) {
                    payment.moveTo(PaymentStatus.PARTIALLY_REFUNDED);
                }
                paymentRepo.save(payment);
                return;
            } catch (ObjectOptimisticLockingFailureException e) {
                if (attempt == 3) {
                    throw e;
                }
            }
        }
    }
}
