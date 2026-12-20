/*
package com.manvi.productcatalogservice.exception;


import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(AuthServiceUnavailableException.class)
    ResponseEntity<ProblemDetail> handleAuthDown(AuthServiceUnavailableException e){

        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE,
                "We cannot check your login right now. Please try again in a few seconds.");

        problem.setTitle("Login check unavailable");

        // we don't need ResponseEntity just to set the HTTP status because Spring recognizes the status stored in ProblemDetail but in our case we need to provide custom header
        // default header used by spring in case of just ProblemDetail  -> Content-Type: application/problem+json
        //

        return ResponseEntity.status(problem.getStatus()) //prevents accidental inconsistency between the HTTP response status and the status inside ProblemDetail.
                .header("Retry-After", "5")
                .body(problem);
    }


}
*/
