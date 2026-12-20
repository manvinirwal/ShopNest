package com.manvi.userauthservice.controller;

import com.manvi.userauthservice.service.JwtService;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class JwksControllerTest {

    private final JwtService jwtService = mock(JwtService.class);
    private final JwksController controller = new JwksController(jwtService);

    @Test
    void jwks_returnsSinglePublicKeyUnderKeys() {
        Map<String, Object> jwk = Map.of("kty", "RSA", "kid", "key-1", "n", "abc", "e", "AQAB");
        when(jwtService.publicKeyAsJwk()).thenReturn(jwk);

        Map<String, Object> response = controller.jwks();

        assertThat(response).containsOnlyKeys("keys");
        assertThat(response.get("keys")).isEqualTo(java.util.List.of(jwk));
    }
}
