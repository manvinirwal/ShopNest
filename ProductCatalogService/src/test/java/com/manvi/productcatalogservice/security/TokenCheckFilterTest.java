/*
package com.manvi.productcatalogservice.security;

import com.manvi.productcatalogservice.client.AuthClient;
import com.manvi.productcatalogservice.dto.AuthUserDto;
import com.manvi.productcatalogservice.exception.AuthServiceUnavailableException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.servlet.HandlerExceptionResolver;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TokenCheckFilterTest {

    private AuthClient authClient;
    private HandlerExceptionResolver exceptionResolver;
    private HttpServletRequest request;
    private HttpServletResponse response;
    private FilterChain filterChain;
    private TokenCheckFilter filter;

    @BeforeEach
    void setUp() {
        authClient = mock(AuthClient.class);
        exceptionResolver = mock(HandlerExceptionResolver.class);
        request = mock(HttpServletRequest.class);
        response = mock(HttpServletResponse.class);
        filterChain = mock(FilterChain.class);
        filter = new TokenCheckFilter(authClient, exceptionResolver);
    }

    @Test
    void getRequest_passesThroughWithoutCheckingToken() throws Exception {
        when(request.getMethod()).thenReturn("GET");

        filter.doFilterInternal(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
        verify(authClient, never()).validateToken(any());
    }

    @Test
    void writeWithoutAuthorizationHeader_returns401() throws Exception {
        when(request.getMethod()).thenReturn("POST");
        when(request.getHeader("Authorization")).thenReturn(null);

        filter.doFilterInternal(request, response, filterChain);

        verify(response).setStatus(HttpStatus.UNAUTHORIZED.value());
        verify(filterChain, never()).doFilter(request, response);
        verify(authClient, never()).validateToken(any());
    }

    @Test
    void writeWhenAuthServiceRejectsToken_returns401() throws Exception {
        when(request.getMethod()).thenReturn("POST");
        when(request.getHeader("Authorization")).thenReturn("Bearer bad");
        HttpClientErrorException.Unauthorized unauthorized =
                (HttpClientErrorException.Unauthorized) HttpClientErrorException.create(
                        HttpStatus.UNAUTHORIZED, "Unauthorized", HttpHeaders.EMPTY, new byte[0], null);
        when(authClient.validateToken("Bearer bad")).thenThrow(unauthorized);

        filter.doFilterInternal(request, response, filterChain);

        verify(response).setStatus(HttpStatus.UNAUTHORIZED.value());
        verify(filterChain, never()).doFilter(request, response);
        verify(exceptionResolver, never()).resolveException(any(), any(), any(), any());
    }

    @Test
    void writeWhenAuthServiceIsDown_delegatesToExceptionResolver() throws Exception {
        when(request.getMethod()).thenReturn("POST");
        when(request.getHeader("Authorization")).thenReturn("Bearer abc");
        RestClientException failure = new RestClientException("connection refused");
        when(authClient.validateToken("Bearer abc")).thenThrow(failure);

        filter.doFilterInternal(request, response, filterChain);

        ArgumentCaptor<Exception> captor = ArgumentCaptor.forClass(Exception.class);
        verify(exceptionResolver).resolveException(eq(request), eq(response), isNull(), captor.capture());
        assertThat(captor.getValue()).isInstanceOf(AuthServiceUnavailableException.class);
        assertThat(captor.getValue().getCause()).isSameAs(failure);
        verify(filterChain, never()).doFilter(request, response);
    }

    @Test
    void deleteWhenUserIsNotAdmin_returns403() throws Exception {
        when(request.getMethod()).thenReturn("DELETE");
        when(request.getHeader("Authorization")).thenReturn("Bearer abc");
        when(authClient.validateToken("Bearer abc")).thenReturn(userWithRole("USER"));

        filter.doFilterInternal(request, response, filterChain);

        verify(response).setStatus(HttpStatus.FORBIDDEN.value());
        verify(filterChain, never()).doFilter(request, response);
    }

    @Test
    void deleteWhenUserIsAdmin_passesThrough() throws Exception {
        when(request.getMethod()).thenReturn("DELETE");
        when(request.getHeader("Authorization")).thenReturn("Bearer abc");
        when(authClient.validateToken("Bearer abc")).thenReturn(userWithRole("ADMIN"));

        filter.doFilterInternal(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
    }

    @Test
    void writeWhenUserIsNotAdmin_passesThrough() throws Exception {
        when(request.getMethod()).thenReturn("POST");
        when(request.getHeader("Authorization")).thenReturn("Bearer abc");
        when(authClient.validateToken("Bearer abc")).thenReturn(userWithRole("USER"));

        filter.doFilterInternal(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
    }

    private AuthUserDto userWithRole(String role) {
        AuthUserDto user = new AuthUserDto();
        user.setEmail("test@example.com");
        user.setRole(role);
        return user;
    }
}
*/
