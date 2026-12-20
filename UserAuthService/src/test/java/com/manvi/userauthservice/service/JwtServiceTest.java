package com.manvi.userauthservice.service;

import com.manvi.userauthservice.model.Role;
import com.manvi.userauthservice.model.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.spec.RSAPublicKeySpec;
import java.util.Base64;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final String AUDIENCE = "shopnest-api";

    private final JwtService jwtService = new JwtService(900, AUDIENCE);

    JwtServiceTest() throws Exception {
    }

    @Test
    void generateToken_containsUserIdRoleIssuerAudienceKeyIdAndExpiry() throws Exception {
        User user = user(42L, Role.ADMIN);

        String token = jwtService.generateToken(user);

        Claims claims = jwtService.parseToken(token);
        assertThat(claims.getSubject()).isEqualTo("42");
        assertThat(claims.get("role", String.class)).isEqualTo("ADMIN");
        assertThat(claims.getIssuer()).isEqualTo("userauthservice");
        assertThat(claims.getAudience()).containsExactly(AUDIENCE);
        assertThat(claims.getExpiration().getTime() - claims.getIssuedAt().getTime())
                .isEqualTo(900_000L);

        String kid = Jwts.parser()
                .verifyWith(publicKeyFromJwk())
                .build()
                .parseSignedClaims(token)
                .getHeader()
                .getKeyId();
        assertThat(kid).isEqualTo(jwtService.publicKeyAsJwk().get("kid"));
    }

    @Test
    void generateToken_usesRs256() throws Exception {
        String token = jwtService.generateToken(user(1L, Role.USER));

        String header = new String(Base64.getUrlDecoder().decode(token.split("\\.")[0]));
        assertThat(header).contains("\"alg\":\"RS256\"");
    }

    @Test
    void parseToken_rejectsTokenSignedWithDifferentKey() throws Exception {
        JwtService otherService = new JwtService(900, AUDIENCE);
        String token = otherService.generateToken(user(1L, Role.USER));

        assertThatThrownBy(() -> jwtService.parseToken(token))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void parseToken_rejectsExpiredToken() throws Exception {
        JwtService expiredService = new JwtService(-1, AUDIENCE);
        String token = expiredService.generateToken(user(1L, Role.USER));

        assertThatThrownBy(() -> expiredService.parseToken(token))
                .isInstanceOf(ExpiredJwtException.class);
    }

    @Test
    void parseToken_rejectsMalformedToken() {
        assertThatThrownBy(() -> jwtService.parseToken("not-a-jwt"))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void publicKeyAsJwk_returnsRsaSigningJwkWithExpectedFields() {
        Map<String, Object> jwk = jwtService.publicKeyAsJwk();

        assertThat(jwk)
                .containsEntry("kty", "RSA")
                .containsEntry("use", "sig")
                .containsEntry("alg", "RS256");
        assertThat((String) jwk.get("kid")).isNotBlank();
        assertThat((String) jwk.get("n")).doesNotContain("=").doesNotContain("+").doesNotContain("/");
        assertThat((String) jwk.get("e")).doesNotContain("=").doesNotContain("+").doesNotContain("/");
    }

    @Test
    void publicKeyAsJwk_encodesTheSameKeyThatVerifiesIssuedTokens() throws Exception {
        Map<String, Object> jwk = jwtService.publicKeyAsJwk();
        BigInteger modulus = new BigInteger(1, Base64.getUrlDecoder().decode((String) jwk.get("n")));
        BigInteger exponent = new BigInteger(1, Base64.getUrlDecoder().decode((String) jwk.get("e")));

        assertThat(exponent).isEqualTo(BigInteger.valueOf(65537));
        assertThat(modulus.bitLength()).isEqualTo(2048);

        PublicKey reconstructed = KeyFactory.getInstance("RSA")
                .generatePublic(new RSAPublicKeySpec(modulus, exponent));
        String token = jwtService.generateToken(user(7L, Role.USER));

        Claims claims = Jwts.parser()
                .verifyWith(reconstructed)
                .build()
                .parseSignedClaims(token)
                .getPayload();
        assertThat(claims.getSubject()).isEqualTo("7");
    }

    private PublicKey publicKeyFromJwk() throws Exception {
        Map<String, Object> jwk = jwtService.publicKeyAsJwk();
        BigInteger modulus = new BigInteger(1, Base64.getUrlDecoder().decode((String) jwk.get("n")));
        BigInteger exponent = new BigInteger(1, Base64.getUrlDecoder().decode((String) jwk.get("e")));
        return KeyFactory.getInstance("RSA").generatePublic(new RSAPublicKeySpec(modulus, exponent));
    }

    private static User user(Long id, Role role) {
        User user = new User();
        user.setId(id);
        user.setEmail("user@example.com");
        user.setRole(role);
        return user;
    }
}
