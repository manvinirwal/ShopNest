/*
package com.manvi.productcatalogservice.exception;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;

class ApiExceptionHandlerTest {

    @Test
    void handleAuthDown_returns503ProblemDetailWithRetryAfterHeader() {
        ApiExceptionHandler handler = new ApiExceptionHandler();
        RuntimeException cause = new RuntimeException("connection refused");

        ResponseEntity<ProblemDetail> response =
                handler.handleAuthDown(new AuthServiceUnavailableException(cause));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(response.getHeaders().getFirst("Retry-After")).isEqualTo("5");
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getStatus()).isEqualTo(503);
        assertThat(response.getBody().getTitle()).isEqualTo("Login check unavailable");
        assertThat(response.getBody().getDetail())
                .isEqualTo("We cannot check your login right now. Please try again in a few seconds.");
    }

    @Test
    void authServiceUnavailableException_keepsMessageAndCause() {
        RuntimeException cause = new RuntimeException("timeout");

        AuthServiceUnavailableException exception = new AuthServiceUnavailableException(cause);

        assertThat(exception.getMessage()).isEqualTo("The auth service is not answering");
        assertThat(exception.getCause()).isSameAs(cause);
    }
}
*/
