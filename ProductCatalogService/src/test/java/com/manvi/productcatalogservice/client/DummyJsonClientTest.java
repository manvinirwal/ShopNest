package com.manvi.productcatalogservice.client;

import com.manvi.productcatalogservice.dto.DummyJsonProductDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class DummyJsonClientTest {

    private MockRestServiceServer server;
    private DummyJsonClient dummyJsonClient;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        dummyJsonClient = new DummyJsonClient(builder, "http://dummy");
    }

    @Test
    void getProduct_found_returnsProduct() {
        server.expect(requestTo("http://dummy/products/1"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {
                          "id": 1,
                          "title": "Mascara",
                          "description": "Volumizing",
                          "price": 9.99,
                          "category": "beauty",
                          "thumbnail": "http://img/1.png"
                        }""", MediaType.APPLICATION_JSON));

        DummyJsonProductDto product = dummyJsonClient.getProduct(1L);

        assertThat(product.getId()).isEqualTo(1L);
        assertThat(product.getTitle()).isEqualTo("Mascara");
        assertThat(product.getDescription()).isEqualTo("Volumizing");
        assertThat(product.getPrice()).isEqualTo(new BigDecimal("9.99"));
        assertThat(product.getCategory()).isEqualTo("beauty");
        assertThat(product.getThumbnail()).isEqualTo("http://img/1.png");
        server.verify();
    }

    @Test
    void getProduct_notFound_returnsNull() {
        server.expect(requestTo("http://dummy/products/99"))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThat(dummyJsonClient.getProduct(99L)).isNull();
        server.verify();
    }

    @Test
    void getProduct_noContent_returnsNull() {
        server.expect(requestTo("http://dummy/products/2"))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));

        assertThat(dummyJsonClient.getProduct(2L)).isNull();
        server.verify();
    }

    @Test
    void getProduct_non2xxResponse_returnsNull() {
        server.expect(requestTo("http://dummy/products/3"))
                .andRespond(withStatus(HttpStatus.FOUND));

        assertThat(dummyJsonClient.getProduct(3L)).isNull();
        server.verify();
    }

    @Test
    void getAllProducts_returnsProductsList() {
        server.expect(requestTo("http://dummy/products?limit=0"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {
                          "products": [
                            {
                              "id": 1,
                              "title": "Mascara",
                              "description": "Volumizing",
                              "price": 9.99,
                              "category": "beauty",
                              "thumbnail": "http://img/1.png"
                            },
                            {
                              "id": 2,
                              "title": "Lamp",
                              "description": "Bright",
                              "price": 150.00,
                              "category": "home",
                              "thumbnail": "http://img/2.png"
                            }
                          ]
                        }""", MediaType.APPLICATION_JSON));

        List<DummyJsonProductDto> products = dummyJsonClient.getAllProducts();

        assertThat(products).hasSize(2);
        assertThat(products.get(0).getTitle()).isEqualTo("Mascara");
        assertThat(products.get(1).getTitle()).isEqualTo("Lamp");
        server.verify();
    }
}
