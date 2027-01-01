package com.manvi.paymentservice.exception;



import com.manvi.paymentservice.gateway.GatewayException;

import lombok.extern.slf4j.Slf4j;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@Slf4j
@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail handleDataIntegrityViolation(
            DataIntegrityViolationException e) {

        // Log internal database details.
        log.error("Database integrity violation", e);

        // Do not expose database internals to the client.
        return ProblemDetail.forStatusAndDetail(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "Unable to persist payment"
        );
    }


    @ExceptionHandler(GatewayException.class)
    public ProblemDetail handleGatewayException(
            GatewayException e) {

        // Log the gateway error internally.
        log.error("Payment gateway operation failed", e);

        // Return a generic error without exposing gateway internals.
        return ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_GATEWAY,
                "Unable to complete payment gateway operation"
        );
    }

    // A move that the status does not allow, for example PAID to PENDING.

    @ExceptionHandler(IllegalStateException.class)

    public ProblemDetail illegalMove(IllegalStateException e) {

        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());

        problem.setTitle("Not allowed for this payment");

        return problem;

    }


    // Two updates of the same payment came at the same moment, and ours was the second. The caller can try again.
    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    public ProblemDetail changedAtTheSameMoment(ObjectOptimisticLockingFailureException e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
                "The payment was changed at the same moment. Please try again.");
        problem.setTitle("Changed by somebody else");
        return problem;
    }
}
