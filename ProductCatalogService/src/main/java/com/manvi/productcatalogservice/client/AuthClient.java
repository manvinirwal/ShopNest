/*
package com.manvi.productcatalogservice.client;

import com.manvi.productcatalogservice.dto.AuthUserDto;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.resilience.annotation.Retryable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClient;

// The one place that talks to the auth service
@Component
public class AuthClient {

    private final RestClient restClient;
    //AuthClient, GroqClient, and the new DummyJsonClient —  they all build from the auto-configured RestClient.Builder.
    //- spring.http.clients.connect-timeout / read-timeout bind to HttpClientsProperties and become the HttpClientSettings bean (spring-boot-http-client, Boot 4.1.1).
    //     - RestClientAutoConfiguration → RestClientBuilderConfigurer.configure() calls builder.requestFactory(requestFactoryBuilder.build(settings)).                                MCP
    //     - Your clients only add .baseUrl(...), so the pre-configured request factory (with both timeouts) is kept. Same path exists for RestTemplateBuilder.                        • context7                  Connected


    public AuthClient(RestClient.Builder builder, @Value("${auth.service.url}") String authServiceUrl) {
        this.restClient = builder.baseUrl(authServiceUrl).build();
    }

    // Retry only when the other side says "I am having a bad moment" (HTTP 5xx).
   // Wait 200 ms, then 400, then 800, each time a little random.
    @Retryable(includes = HttpServerErrorException.class,
            maxRetries = 3, delay = 200, multiplier = 2, jitter = 100)
    public AuthUserDto validateToken(String authorizationHeader) {
        //send a GET to this path
        return restClient.get()
                .uri("/auth/validateToken")
                .header("Authorization", authorizationHeader)
                .retrieve() //.retrieve() is used to prepare to retrieve and process the HTTP response from the server after defining the request.
                .body(AuthUserDto.class);
    }
}

*/
