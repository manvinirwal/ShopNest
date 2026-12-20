/*
package com.manvi.productcatalogservice.security;

import com.manvi.productcatalogservice.client.AuthClient;
import com.manvi.productcatalogservice.dto.AuthUserDto;
import com.manvi.productcatalogservice.exception.AuthServiceUnavailableException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.restclient.RestTemplateBuilder;
import org.springframework.http.*;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

import java.io.IOException;

@Component
public class TokenCheckFilter extends OncePerRequestFilter {
    //@Component: Spring Boot registers it as a filter for every URL
    private final AuthClient authClient;
    //HandlerExceptionResolver is a Spring MVC interface responsible for resolving exceptions into appropriate HTTP responses.
    //we  are injecting it so that exceptions occurring inside the filter can be handled by your @RestControllerAdvice[ApiExceptionHandler].
    //Normally, when an exception occurs inside a controller or service called by a controller, Spring MVC automatically invokes its exception-handling mechanism.
    //However,  TokenCheckFilter executes before the DispatcherServlet.
    // If AuthClient throws an exception inside TokenCheckFilter, the exception occurs outside the normal Spring MVC exception-handling boundary.Therefore, @RestControllerAdvice does not automatically handle it.
    //HandlerExceptionResolver allows us to manually delegate such exceptions to Spring MVC.@Qualifier("handlerExceptionResolver") selects the composite resolver configured by Spring MVC.
    private final HandlerExceptionResolver exceptionResolver;

    public TokenCheckFilter(AuthClient authClient,
                            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver exceptionResolver) {
        this.authClient = authClient;
        this.exceptionResolver = exceptionResolver;
    }



    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain) throws ServletException, IOException {
        //A read goes straight through
        if(request.getMethod().equals("GET")){
            filterChain.doFilter(request, response);
            return;
        }
        // forward the same header. The auth service answers with the email and the role.
        String header = request.getHeader("Authorization");
        // A change with no pass is turned away: 401.
        if(header == null ){

            response.setStatus(HttpStatus.UNAUTHORIZED.value());
            return;
        }

        AuthUserDto user;


        try {
            user = authClient.validateToken(header);
        } catch (HttpClientErrorException.Unauthorized e) {
            //401 from the auth service: the token is bad or expired. We answer 401.
            response.setStatus(HttpStatus.UNAUTHORIZED.value());
            return;
        } catch (RestClientException e) {
            //Any other problem (the auth service is down): 503 Service Unavailable. This means "we cannot check right now", not "you are not allowed".
            // hand the problem to our @RestControllerAdvice, so the caller gets a clear 503
            // third argumnet is null which represnt controller Handler->
            // A controller handler is the component responsible for processing a particular HTTP request. In a typical Spring REST API, it is a specific controller method.
            // The DispatcherServlet uses HandlerMapping to identify the appropriate handler.

            // The resolver uses the controller handler information to look for controller-specific exception handlers before considering applicable global exception handlers.

// if Controller handler provided	in third arguemnet then Spring looks for @ExceptionHandler in Controller-specific handlers, then applicable global handlers
// if third argument  is null  then Spring looks for @ExceptionHandler	in Applicable global handlers that do not require controller type information
            // since our ApiExceptionHandler is an unrestricted @RestControllerAdvice, Spring can find it even when the handler is null.
            //AuthClient throws an exception inside TokenCheckFilter.
            //At this point:
            //- The request has not reached DispatcherServlet.
            //- HandlerMapping has not been consulted.
            //- No controller method has been selected.
            //Therefore, we pass null because no handler is available yet.
            exceptionResolver.resolveException(request, response, null, new AuthServiceUnavailableException(e));
            return;
    }


    //The order of the two catch blocks matters (clarification). HttpClientErrorException.Unauthorized is a special kind of RestClientException.

        if(request.getMethod().equals("DELETE") && !"ADMIN".equals(user.getRole())){
            response.setStatus(HttpStatus.FORBIDDEN.value());
            return;

        }

        filterChain.doFilter(request,response);


    }
}
*/
