package com.manvi.productcatalogservice.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;

import java.util.List;

@Configuration
public class SecurityConfig {
    //SecurityConfig  where Spring Security's built-in OAuth2 Resource Server support handles JWT authentication instead of a custom JwtAuthenticationFilter.
    //The main advantage of .oauth2ResourceServer() is that Spring Security already provides the JWT authentication infrastructure that we would otherwise have to implement manual
    /*
     * .oauth2ResourceServer() configures BearerTokenAuthenticationFilter
     * to validate the JWT and populate the SecurityContext.
     *
     * .authorizeHttpRequests() configures AuthorizationFilter,
     * which runs after the authentication filters.
     *
     * AuthorizationFilter delegates to AuthorizationManager to
     * evaluate the request against configured authorization rules
     * using the Authentication available in the SecurityContext.
     *
     * If access is granted, the filter chain continues to the controller.
     * If access is denied, ExceptionTranslationFilter handles the
     * exception and produces the appropriate 401 or 403 response.
     */
    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        //CSRF protection is generally unnecessary for a stateless REST API that exclusively authenticates requests using bearer tokens explicitly supplied in the Authorization header, rather than cookies.
        //Spring Security does not use an HTTP session to store or retrieve the SecurityContext.Every incoming authenticated request must provide its JWT, which is independently validated.
        http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.GET, "/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/products/search/**").permitAll()
                        .requestMatchers(HttpMethod.DELETE, "/products/**").hasRole("ADMIN")
                        .anyRequest().authenticated())
                .oauth2ResourceServer(oauth -> oauth
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(roleConverter())));

        /* last line instructs Spring Security to:
        - Register BearerTokenAuthenticationFilter.
         - Extract the JWT from the Authorization header.
        - Delegate JWT authentication to JwtAuthenticationProvider.
        - Use JwtDecoder to verify the signature and validate configured claims.
         - Use the custom authentication converter to map JWT claims to Spring Security authorities.
        - Create a JwtAuthenticationToken and store it in the SecurityContext.*/

        return http.build();
    }


/*This method creates and configures a JwtDecoder bean, which Spring Security uses internally to verify and validate incoming JWTs in ProductCatalogService.

We are telling Spring Security two things:
        - How to verify the signature: Where to obtain AuthService's public keys.
        - How to validate the claims: Which issuer, audience and timestamps are acceptable.
        JwtDecoder is a Spring Security interface, and NimbusJwtDecoder is one of its implementations.

        This line configures the decoder to obtain public keys from AuthService's JWKS endpoint.

        When a JWT arrives, the decoder:
        - Reads the JWT header containing kid and alg.
        - Selects a compatible public key from the trusted JWKS.
        - Verifies the JWT signature using that public key.
        - Decodes the JWT into a Jwt object.
        The public keys can be cached, so ProductCatalogService does not need to contact AuthService for every incoming request.

        Also, creating the decoder does not necessarily fetch the public keys immediately. They can be fetched when needed during token verification.

        Configure claim validation
            decoder.setJwtValidator(tokenValidator(issuer, audience));
            setJwtValidator() replaces the decoder's existing claim validator. Therefore, custom validator should preserve the necessary timestamp validations as well.


            Signature verification alone is not sufficient.

            A JWT can have a valid signature but still be expired or intended for a different service.
            Validation	Question answered
            Signature	Was the token signed using a trusted signing key, and is it unmodified?
            Issuer (iss)	Was it issued by the expected AuthService?
            Audience (aud)	Is it intended for ProductCatalogService?
            Expiration (exp)	Has the token expired?
            Not before (nbf)	Is the token valid yet?

            The tokenValidator() method defines these claim validation rules.
        */

    // Read the public key from the auth service's key list, and check the token's issuer, audience and end time.
    @Bean
    public JwtDecoder jwtDecoder(
            @Value("${shopnest.auth.jwk-set-uri}") String jwkSetUri,
            @Value("${shopnest.auth.issuer}") String issuer,
            @Value("${shopnest.auth.audience}") String audience) {

        // Configure the decoder with AuthService's trusted JWKS URL.
        // The decoder obtains and caches public keys, selects the
        // appropriate key using kid, and verifies the JWT signature.
        NimbusJwtDecoder decoder =
                NimbusJwtDecoder.withJwkSetUri(jwkSetUri).build();

        // Signature verification alone is not sufficient.
        // Configure claim validation for issuer, audience and timestamps.
        decoder.setJwtValidator(tokenValidator(issuer, audience));

        // Register the decoder as a Spring bean.
        // JwtAuthenticationProvider uses this decoder internally
        // to authenticate incoming bearer tokens.
        return decoder;
    }

    private OAuth2TokenValidator<Jwt> tokenValidator(
            String issuer, String audience) {

        // Validates issuer and default timestamp constraints.
        OAuth2TokenValidator<Jwt> issuerValidator =
                JwtValidators.createDefaultWithIssuer(issuer);

        // Validates that the JWT is intended for this service.
        OAuth2TokenValidator<Jwt> audienceValidator =
                new JwtClaimValidator<List<String>>(
                        "aud",
                        aud -> aud != null && aud.contains(audience)
                );

        // Both validators must succeed.
        return new DelegatingOAuth2TokenValidator<>(
                issuerValidator,
                audienceValidator
        );
    }


    //Our token has "role": "ADMIN", and Spring's hasRole("ADMIN") looks for an authority named ROLE_ADMIN.
    // By default Spring does not read our claim, so we tell it two things: read the claim role, and put ROLE_ in front.
    // JwtAuthenticationConverter uses this to turn the checked token into the logged-in user with that role
    //This method configures a JwtAuthenticationConverter, which converts a validated Jwt object into an authenticated JwtAuthenticationToken.
    //Its main purpose in our implementation is to tell Spring Security how to extract roles from our JWT and convert them into GrantedAuthority objects.
    private JwtAuthenticationConverter roleConverter() {

        // Extracts GrantedAuthority objects from JWT claims.
        JwtGrantedAuthoritiesConverter authorities =
                new JwtGrantedAuthoritiesConverter();

        // Read our custom "role" claim instead of default scope/scp.
        authorities.setAuthoritiesClaimName("role");

        // Convert ADMIN to ROLE_ADMIN, CUSTOMER to ROLE_USER.
        // hasRole("ADMIN") internally checks for ROLE_ADMIN.
        authorities.setAuthorityPrefix("ROLE_");

        // Converts a validated Jwt into JwtAuthenticationToken.
        JwtAuthenticationConverter converter =
                new JwtAuthenticationConverter();

        // Customize how the authentication converter extracts authorities.
        converter.setJwtGrantedAuthoritiesConverter(authorities);

        return converter;
    }
}



/*
 * Internal Authentication Flow — OAuth2 Resource Server
 *
 * 1. Incoming HTTP Request
 *    Client sends JWT in the Authorization header (Bearer token).
 *
 * 2. BearerTokenAuthenticationFilter
 *    Extracts the JWT and passes an unauthenticated
 *    BearerTokenAuthenticationToken to AuthenticationManager.
 *
 * 3. AuthenticationManager (ProviderManager)
 *    Delegates authentication to JwtAuthenticationProvider.
 *
 * 4. JwtAuthenticationProvider
 *    Uses JwtDecoder to validate the JWT and
 *    JwtAuthenticationConverter to create Authentication.
 *
 * 5. JwtDecoder
 *    - Selects the public key from the trusted JWKS using kid.
 *    - Verifies the JWT signature using the public key.
 *    - Validates expiration, issuer, audience, etc., as configured.
 *    - Returns a validated Jwt object containing headers and claims.
 *
 * 6. JwtAuthenticationConverter
 *    Converts the validated Jwt into JwtAuthenticationToken.
 *    Our custom roleConverter() maps the role claim to authorities.
 *    Example: role = "ADMIN" -> ROLE_ADMIN.
 *
 * 7. JwtAuthenticationToken (authenticated Authentication object)
 *    - Principal   : Validated Jwt object (by default).
 *    - Name        : JWT subject (local user ID, by default).
 *    - Authorities : [ROLE_ADMIN], [ROLE_CUSTOMER], etc.
 *    - Authenticated: true.
 *
 * 8. SecurityContextHolder
 *    BearerTokenAuthenticationFilter stores the authenticated
 *    Authentication object in the SecurityContext.
 *
 * 9. AuthorizationFilter
 *    Checks the user's authorities against the configured rules
 *    such as permitAll(), authenticated() and hasRole("ADMIN").
 *
 * AuthorizationFilter is a built-in Spring Security filter that is automatically configured when you use:
.authorizeHttpRequests(auth -> auth
        .requestMatchers(HttpMethod.GET, "/**").permitAll()
        .requestMatchers(HttpMethod.DELETE, "/products/**").hasRole("ADMIN")
        .anyRequest().authenticated())
        *
       Remember the distinction:
- Authentication: JwtAuthenticationProvider establishes who the user is.
- Authorization: AuthorizationFilter determines what the authenticated user is allowed to do.
 *
 * 10. Controller
 *     If authorized, the request reaches the controller.
 *     Spring MVC can inject the Authentication object if required.
 *
 * Failure handling:
 * - Missing token on a protected endpoint or invalid token -> 401.
 * - Valid authentication but insufficient permissions       -> 403.
 *
 * Spring Security provides this entire authentication infrastructure
 * through .oauth2ResourceServer(). We do not need to implement
 * a custom JwtAuthenticationFilter or parseToken() method.
 *
 * ProductCatalogService verifies the JWT independently using
 * AuthService's public key, without calling AuthService for
 * validation on every request. Public keys can be cached.
 */




