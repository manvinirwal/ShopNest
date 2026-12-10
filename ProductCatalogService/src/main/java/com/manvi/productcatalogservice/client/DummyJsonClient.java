package com.manvi.productcatalogservice.client;

import com.manvi.productcatalogservice.dto.DummyJsonProductDto;
import com.manvi.productcatalogservice.dto.DummyJsonProductListDto;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.util.List;

// The one place that talks to DummyJSON
@Component
public class DummyJsonClient {

    private final RestClient restClient;

    public DummyJsonClient(RestClient.Builder builder,
                           @Value("${dummyjson.url:https://dummyjson.com}") String dummyJsonUrl) {
        this.restClient = builder.baseUrl(dummyJsonUrl).build();
    }

    public DummyJsonProductDto getProduct(Long id) {
        try {
            ResponseEntity<DummyJsonProductDto> response = restClient.get()
                    .uri("/products/{id}", id)
                    .retrieve()
                    .toEntity(DummyJsonProductDto.class);
            if (response.getStatusCode().is2xxSuccessful() && response.hasBody()) {
                return response.getBody();
            }
            return null;
        } catch (HttpClientErrorException.NotFound e) {
            return null;
        }
    }

    public List<DummyJsonProductDto> getAllProducts() {
        //separate DummyJsonProductListDto because the external API returns a JSON object containing a list of products, not a JSON array directly.
        ResponseEntity<DummyJsonProductListDto> response = restClient.get()
                .uri("/products?limit=0")
                .retrieve()
                .toEntity(DummyJsonProductListDto.class);
        //?limit=0 means "give me all of them".
        return response.getBody().getProducts();
    }
}
