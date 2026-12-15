package com.manvi.productcatalogservice.service;

import com.manvi.productcatalogservice.client.DummyJsonClient;
import com.manvi.productcatalogservice.dto.DummyJsonProductDto;
import com.manvi.productcatalogservice.dto.ProductDto;
import com.manvi.productcatalogservice.model.Product;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DummyProductServiceTest {

    private final DummyJsonClient dummyJsonClient = mock(DummyJsonClient.class);
    private final DummyProductService service = new DummyProductService(dummyJsonClient);

    @Test
    void unsupportedOperations_returnNullOrFalse() {
        UUID id = UUID.randomUUID();
        assertThat(service.getProductById(id)).isNull();
        assertThat(service.createProduct(new ProductDto())).isNull();
        assertThat(service.deleteProductById(id)).isFalse();
        assertThat(service.updateProduct(id, new ProductDto())).isNull();
        assertThat(service.patchProduct(id, new ProductDto())).isNull();
        assertThat(service.getProductsInPriceRange(BigDecimal.ONE, BigDecimal.TEN,
                PageRequest.of(0, 10))).isNull();
    }

    @Test
    void getAllProducts_mapsDummyJsonProducts() {
        DummyJsonProductDto dto = new DummyJsonProductDto();
        dto.setId(1L);
        dto.setTitle("Mascara");
        dto.setDescription("Volumizing");
        dto.setPrice(new BigDecimal("9.99"));
        dto.setCategory("beauty");
        dto.setThumbnail("http://img/1.png");
        when(dummyJsonClient.getAllProducts()).thenReturn(List.of(dto));

        List<Product> products = service.getAllProducts();

        assertThat(products).hasSize(1);
        Product product = products.get(0);
        assertThat(product.getName()).isEqualTo("Mascara");
        assertThat(product.getDescription()).isEqualTo("Volumizing");
        assertThat(product.getPrice()).isEqualTo(new BigDecimal("9.99"));
        assertThat(product.getImageUrl()).isEqualTo("http://img/1.png");
        assertThat(product.getCategory().getName()).isEqualTo("beauty");
    }

    @Test
    void getAllProducts_emptyClientResponse_returnsEmptyList() {
        when(dummyJsonClient.getAllProducts()).thenReturn(List.of());

        assertThat(service.getAllProducts()).isEmpty();
    }
}
