package com.manvi.productcatalogservice.client;

import com.manvi.productcatalogservice.dto.GroqPitchResponseDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class GroqClientTest {

    private MockRestServiceServer server;
    private GroqClient groqClient;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        groqClient = new GroqClient(builder, "http://groq", "test-key");
    }

    @Test
    void chat_postsBodyWithBearerTokenAndReturnsResponse() {
        String responseJson = """
                {
                  "choices": [
                    {
                      "message": {
                        "content": "Glow up for $9.99!"
                      }
                    }
                  ]
                }""";
        server.expect(requestTo("http://groq"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer test-key"))
                .andExpect(content().json("{\"model\":\"openai/gpt-oss-20b\"}", false))
                .andRespond(withSuccess(responseJson, MediaType.APPLICATION_JSON));

        Map<String, Object> body = Map.of(
                "model", "openai/gpt-oss-20b",
                "messages", List.of(Map.of("role", "user", "content", "hi")));

        GroqPitchResponseDto response = groqClient.chat(body);

        assertThat(response.getChoices()).hasSize(1);
        assertThat(response.getChoices().get(0).getMessage().getContent())
                .isEqualTo("Glow up for $9.99!");
        server.verify();
    }
}
