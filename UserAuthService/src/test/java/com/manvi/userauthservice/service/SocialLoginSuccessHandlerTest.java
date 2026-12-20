package com.manvi.userauthservice.service;

import com.manvi.userauthservice.model.Role;
import com.manvi.userauthservice.model.User;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SocialLoginSuccessHandlerTest {

    private final SocialLoginService socialLoginService = mock(SocialLoginService.class);
    private final JwtService jwtService = mock(JwtService.class);
    private final SocialLoginSuccessHandler handler =
            new SocialLoginSuccessHandler(socialLoginService, jwtService);

    @Test
    void onAuthenticationSuccess_usesRegistrationIdAndProviderUserIdAndWritesJsonToken()
            throws Exception {
        DefaultOAuth2User principal = new DefaultOAuth2User(
                List.of(new SimpleGrantedAuthority("ROLE_USER")),
                Map.of("sub", "google-sub-123", "name", "Jane"),
                "sub");
        OAuth2AuthenticationToken authentication = new OAuth2AuthenticationToken(
                principal, principal.getAuthorities(), "google");
        User user = new User();
        user.setId(9L);
        user.setRole(Role.USER);
        when(socialLoginService.findOrCreate("google", "google-sub-123")).thenReturn(user);
        when(jwtService.generateToken(user)).thenReturn("signed-jwt");
        MockHttpServletResponse response = new MockHttpServletResponse();

        handler.onAuthenticationSuccess(new MockHttpServletRequest(), response, authentication);

        assertThat(response.getContentType()).isEqualTo("application/json");
        assertThat(response.getContentAsString()).isEqualTo("{\"token\":\"signed-jwt\"}");
    }
}
