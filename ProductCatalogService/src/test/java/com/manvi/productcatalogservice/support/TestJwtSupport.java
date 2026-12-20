package com.manvi.productcatalogservice.support;

import com.sun.net.httpserver.HttpServer;

import java.io.OutputStream;
import java.math.BigInteger;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Test helper that serves a JWKS endpoint for a locally generated RSA key pair
 * and signs RS256 tokens with that same key pair.
 */
public final class TestJwtSupport {

    public static final String ISSUER = "userauthservice";
    public static final String AUDIENCE = "shopnest-api";
    public static final String KID = "test-key";

    private static final Object LOCK = new Object();
    private static KeyPair keyPair;
    private static HttpServer server;
    private static String jwksUrl;

    private TestJwtSupport() {
    }

    public static KeyPair keyPair() {
        ensureStarted();
        return keyPair;
    }

    public static String jwksUrl() {
        ensureStarted();
        return jwksUrl;
    }

    public static KeyPair newRsaKeyPair() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public static String token(String role) {
        long now = Instant.now().getEpochSecond();
        return token(role, ISSUER, AUDIENCE, now - 60, now + 3600, keyPair(), KID);
    }

    public static String expiredToken(String role) {
        long now = Instant.now().getEpochSecond();
        return token(role, ISSUER, AUDIENCE, now - 3600, now - 60, keyPair(), KID);
    }

    public static String token(String role,
                               String issuer,
                               String audience,
                               long issuedAtSeconds,
                               long expiresAtSeconds,
                               KeyPair signingKey,
                               String kid) {
        try {
            String header = "{\"alg\":\"RS256\",\"typ\":\"JWT\",\"kid\":\"" + kid + "\"}";
            String payload = "{\"sub\":\"42\",\"role\":\"" + role + "\",\"iss\":\"" + issuer
                    + "\",\"aud\":[\"" + audience + "\"],\"iat\":" + issuedAtSeconds
                    + ",\"exp\":" + expiresAtSeconds + "}";
            String signingInput = base64Url(header.getBytes(StandardCharsets.UTF_8))
                    + "." + base64Url(payload.getBytes(StandardCharsets.UTF_8));
            Signature signer = Signature.getInstance("SHA256withRSA");
            signer.initSign(signingKey.getPrivate());
            signer.update(signingInput.getBytes(StandardCharsets.UTF_8));
            return signingInput + "." + base64Url(signer.sign());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static void ensureStarted() {
        synchronized (LOCK) {
            if (server != null) {
                return;
            }
            try {
                keyPair = newRsaKeyPair();
                byte[] jwks = jwksJson((RSAPublicKey) keyPair.getPublic(), KID)
                        .getBytes(StandardCharsets.UTF_8);
                HttpServer httpServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
                httpServer.createContext("/.well-known/jwks.json", exchange -> {
                    exchange.getResponseHeaders().add("Content-Type", "application/json");
                    exchange.sendResponseHeaders(200, jwks.length);
                    try (OutputStream out = exchange.getResponseBody()) {
                        out.write(jwks);
                    }
                });
                ExecutorService executor = Executors.newCachedThreadPool(r -> {
                    Thread thread = new Thread(r, "test-jwks-server");
                    thread.setDaemon(true);
                    return thread;
                });
                httpServer.setExecutor(executor);
                httpServer.start();
                server = httpServer;
                jwksUrl = "http://127.0.0.1:" + httpServer.getAddress().getPort()
                        + "/.well-known/jwks.json";
            } catch (Exception e) {
                throw new IllegalStateException("Could not start test JWKS server", e);
            }
        }
    }

    private static String jwksJson(RSAPublicKey publicKey, String kid) {
        return "{\"keys\":[{\"kty\":\"RSA\",\"use\":\"sig\",\"alg\":\"RS256\",\"kid\":\"" + kid
                + "\",\"n\":\"" + base64UrlUnsigned(publicKey.getModulus())
                + "\",\"e\":\"" + base64UrlUnsigned(publicKey.getPublicExponent()) + "\"}]}";
    }

    private static String base64UrlUnsigned(BigInteger value) {
        byte[] bytes = value.toByteArray();
        if (bytes.length > 1 && bytes[0] == 0) {
            bytes = Arrays.copyOfRange(bytes, 1, bytes.length);
        }
        return base64Url(bytes);
    }

    private static String base64Url(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
