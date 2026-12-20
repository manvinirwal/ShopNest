/*
package com.manvi.productcatalogservice.client;

import com.manvi.productcatalogservice.dto.AuthUserDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class AuthClientTest {

    private MockRestServiceServer server;
    private AuthClient authClient;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        authClient = new AuthClient(builder, "http://auth");
    }

    @Test
    void validateToken_sendsAuthorizationHeaderAndReturnsUser() {
        server.expect(requestTo("http://auth/auth/validateToken"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("Authorization", "Bearer abc"))
                .andRespond(withSuccess("{\"email\":\"test@example.com\",\"role\":\"ADMIN\"}",
                        MediaType.APPLICATION_JSON));

        AuthUserDto user = authClient.validateToken("Bearer abc");

        assertThat(user.getEmail()).isEqualTo("test@example.com");
        assertThat(user.getRole()).isEqualTo("ADMIN");
        server.verify();
    }
}
*/
