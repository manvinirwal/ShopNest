package com.manvi.paymentservice.gateway;

import org.springframework.web.client.RestClientResponseException;

public class GatewayException extends RuntimeException {

    public GatewayException(String message) {
        super(message);
    }

    public GatewayException(String message, Throwable cause) {
        super(message, cause);
    }
    // True when we sent the call and got no answer (a timeout, a broken connection)(Spring may throw a ResourceAccessException, which is not a RestClientResponseException.). Then the gateway may have created the refund.
    // False when it said no (definitive error), or when we never sent the call. For a definitive rejection like RestClientResponseException, we know the refund was not created.
    public boolean outcomeUnknown() {
        return getCause() != null && !(getCause() instanceof RestClientResponseException);
    }
    //The fundamental distinction is:
    //- FAILED: We know the operation did not succeed.
    //- UNKNOWN: We do not know whether the operation succeeded.
}
