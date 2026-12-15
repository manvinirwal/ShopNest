package com.manvi.productcatalogservice.service;

import com.manvi.productcatalogservice.model.Product;
import com.manvi.productcatalogservice.model.enums.State;
import com.manvi.productcatalogservice.repository.ProductRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class ProductSearchIntegrationTest {

    @Autowired
    private StorageProductService service;

    @Autowired
    private ProductRepository productRepo;

    @Value("${spring.datasource.url}")
    private String databaseUrl;

    @BeforeEach
    void emptyTheTestSchema() {
        assertThat(databaseUrl).as("this test deletes every product, so it must use the test schema").contains("_test");
        productRepo.deleteAll();
        productRepo.save(productWithPrice("Pen", "50.00"));
        productRepo.save(productWithPrice("Lamp", "150.00"));
        productRepo.save(productWithPrice("Chair", "250.00"));
    }

    private Product productWithPrice(String name, String price) {
        Product product = new Product();
        product.setName(name);
        product.setPrice(new BigDecimal(price));
        product.setState(State.ACTIVE);
        return product;
    }
    @Test
    void searchProducts_onlyMinPrice_returnsTheProductsFromThatPriceUp() {
        // Act: Search for products with a minimum price of 100.
        // null indicates that there is no maximum price restriction.
        // PageRequest.of(0, 10) requests the first page with up to 10 products.
        Page<Product> page = service.getProductsInPriceRange(new BigDecimal("100"), null, PageRequest.of(0, 10));

        // Assert: Extract the name of each product from the returned page.
        // Verify that exactly Lamp and Chair are returned,
        // irrespective of their order.
        assertThat(page.getContent()).extracting(Product::getName).containsExactlyInAnyOrder("Lamp", "Chair");
        //ensures that there are no additional matching products on subsequent pages.
        assertThat(page.getTotalElements()).isEqualTo(2);
    }
    /*
    Understanding the AssertJ methods
    1. page.getContent()

    Returns the List<Product> contained in the current page.

    2. .extracting(Product::getName)

    Extracts the name from every product in the list.
        """ alternative of extracting


    assertThat(page.getContent()
        .stream()
        .map(Product::getName)
        .toList())
        .containsExactlyInAnyOrder("Lamp", "Chair");
      """

     */


}

