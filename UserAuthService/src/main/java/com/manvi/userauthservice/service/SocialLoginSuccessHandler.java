package com.manvi.userauthservice.service;

import com.manvi.userauthservice.model.User;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

// Runs after GitHub or Google says who the person is.
@Component
@RequiredArgsConstructor
public class SocialLoginSuccessHandler implements AuthenticationSuccessHandler {

    private final SocialLoginService socialLoginService;
    private final JwtService jwtService;

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                        Authentication authentication) throws IOException {
        OAuth2AuthenticationToken login = (OAuth2AuthenticationToken) authentication;

        //  "github" or "google", the registration id we confgured the login in application.properties.
        String provider = login.getAuthorizedClientRegistrationId();

        // The person's id at that provider: GitHub's id, or Google's sub.

        String providerUserId = login.getName();

        User user = socialLoginService.findOrCreate(provider, providerUserId);

        // Since we are currently focusing on the backend, keep the existing JSON response (copy jwt from postman response). A real web page needs a safer hand-over.
        response.setContentType("application/json");
        response.getWriter().write("{\"token\":\"" + jwtService.generateToken(user) + "\"}");

        // when frontend is attahced
        /*After successful Google or GitHub authentication, our SocialLoginSuccessHandler should redirect the browser to ShopNest's frontend application.
        * */
    }
}
