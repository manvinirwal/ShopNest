package com.manvi.productcatalogservice.security;

import com.manvi.productcatalogservice.support.TestJwtSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.security.KeyPair;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = SecurityConfigTest.TestController.class)
@Import({SecurityConfig.class, ServletWebSecurityAutoConfiguration.class,
        SecurityConfigTest.TestController.class})
class SecurityConfigTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtDecoder jwtDecoder;

    @DynamicPropertySource
    static void authProperties(DynamicPropertyRegistry registry) {
        registry.add("shopnest.auth.jwk-set-uri", TestJwtSupport::jwksUrl);
        registry.add("shopnest.auth.issuer", () -> TestJwtSupport.ISSUER);
        registry.add("shopnest.auth.audience", () -> TestJwtSupport.AUDIENCE);
    }

    @Test
    void getRequest_isPermittedWithoutToken() throws Exception {
        mockMvc.perform(get("/products"))
                .andExpect(status().isOk())
                .andExpect(content().string("all"));
    }

    @Test
    void postRequest_withoutToken_returns401() throws Exception {
        mockMvc.perform(post("/products"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void postRequest_withValidUserToken_isAllowed() throws Exception {
        mockMvc.perform(post("/products")
                        .header("Authorization", bearer(TestJwtSupport.token("USER"))))
                .andExpect(status().isOk())
                .andExpect(content().string("created"));
    }

    @Test
    void deleteProduct_withUserToken_returns403() throws Exception {
        mockMvc.perform(delete("/products/{id}", "abc")
                        .header("Authorization", bearer(TestJwtSupport.token("USER"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void deleteProduct_withAdminToken_isAllowed() throws Exception {
        mockMvc.perform(delete("/products/{id}", "abc")
                        .header("Authorization", bearer(TestJwtSupport.token("ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(content().string("deleted"));
    }

    @Test
    void internalImport_withoutToken_returns401() throws Exception {
        mockMvc.perform(post("/internal/products/import"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void internalImport_withValidToken_isAllowed() throws Exception {
        mockMvc.perform(post("/internal/products/import")
                        .header("Authorization", bearer(TestJwtSupport.token("USER"))))
                .andExpect(status().isOk())
                .andExpect(content().string("imported"));
    }

    @Test
    void invalidToken_returns401() throws Exception {
        mockMvc.perform(post("/products")
                        .header("Authorization", "Bearer not-a-jwt"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void expiredToken_returns401() throws Exception {
        mockMvc.perform(post("/products")
                        .header("Authorization", bearer(TestJwtSupport.expiredToken("USER"))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void jwtDecoder_acceptsValidTokenAndReadsClaims() {
        Jwt jwt = jwtDecoder.decode(TestJwtSupport.token("ADMIN"));

        assertThat(jwt.getSubject()).isEqualTo("42");
        assertThat(jwt.getClaimAsString("role")).isEqualTo("ADMIN");
        assertThat(jwt.getClaimAsString("iss")).isEqualTo(TestJwtSupport.ISSUER);
        assertThat(jwt.getAudience()).containsExactly(TestJwtSupport.AUDIENCE);
    }

    @Test
    void jwtDecoder_rejectsWrongIssuer() {
        long now = Instant.now().getEpochSecond();
        String token = TestJwtSupport.token("USER", "someone-else", TestJwtSupport.AUDIENCE,
                now - 60, now + 3600, TestJwtSupport.keyPair(), TestJwtSupport.KID);

        assertThatThrownBy(() -> jwtDecoder.decode(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void jwtDecoder_rejectsWrongAudience() {
        long now = Instant.now().getEpochSecond();
        String token = TestJwtSupport.token("USER", TestJwtSupport.ISSUER, "other-service",
                now - 60, now + 3600, TestJwtSupport.keyPair(), TestJwtSupport.KID);

        assertThatThrownBy(() -> jwtDecoder.decode(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void jwtDecoder_rejectsExpiredToken() {
        assertThatThrownBy(() -> jwtDecoder.decode(TestJwtSupport.expiredToken("USER")))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void jwtDecoder_rejectsTokenSignedByUntrustedKey() {
        KeyPair untrustedKey = TestJwtSupport.newRsaKeyPair();
        long now = Instant.now().getEpochSecond();
        String token = TestJwtSupport.token("ADMIN", TestJwtSupport.ISSUER, TestJwtSupport.AUDIENCE,
                now - 60, now + 3600, untrustedKey, TestJwtSupport.KID);

        assertThatThrownBy(() -> jwtDecoder.decode(token)).isInstanceOf(JwtException.class);
    }

    private static String bearer(String token) {
        return "Bearer " + token;
    }

    @RestController
    public static class TestController {

        @GetMapping("/products")
        String getAllProducts() {
            return "all";
        }

        @PostMapping("/products")
        String createProduct() {
            return "created";
        }

        @DeleteMapping("/products/{id}")
        String deleteProduct(@PathVariable String id) {
            return "deleted";
        }

        @PostMapping("/internal/products/import")
        String importProducts() {
            return "imported";
        }
    }
}
