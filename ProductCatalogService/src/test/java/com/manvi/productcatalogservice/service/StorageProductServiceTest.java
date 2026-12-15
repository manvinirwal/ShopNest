package com.manvi.productcatalogservice.service;

import com.manvi.productcatalogservice.dto.ProductDto;
import com.manvi.productcatalogservice.mapper.ProductMapper;
import com.manvi.productcatalogservice.model.Product;
import com.manvi.productcatalogservice.model.enums.State;
import com.manvi.productcatalogservice.repository.CategoryRepository;
import com.manvi.productcatalogservice.repository.ProductRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.util.UUID;


import static org.assertj.core.api.AssertionsForClassTypes.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;



// Integrates Mockito with JUnit 5.
// Initialize mocks, spies and @InjectMocks before each test.
// No Spring application context is loaded.
@ExtendWith(MockitoExtension.class)
class StorageProductServiceTest {

    // Mock repository to avoid actual database operations.
    @Mock
    private ProductRepository productRepo;

    @Mock
    private CategoryRepository categoryRepo;

    // Creates a spy around a real ProductMapper instance.
    // Unlike @Mock, actual methods execute by default.
    // Mockito also records interactions with the spy,
    // allowing us to verify method calls later.
    @Spy
    private ProductMapper productMapper = new ProductMapper();

    // Creates a real StorageProductService instance and injects
    // the mocked repositories and the ProductMapper spy.
    @InjectMocks
    private StorageProductService service;


    @Test
    void createProduct_clientSendsAnId_savesWithoutItAndWithDates() {

        // Arrange: Stub the repository to return the same product
        // it receives, without performing an actual database operation.

        // any(Product.class) matches any non-null Product argument.
        // thenAnswer() dynamically determines the return value.
        // call.getArgument(0) returns the first argument passed to save().
        when(productRepo.save(any(Product.class)))
                .thenAnswer(call -> call.getArgument(0));

        // Prepare a request DTO containing a client-supplied ID.
        ProductDto input = new ProductDto();
        input.setId(UUID.randomUUID());
        input.setName("Mascara");

        // No stubbing is required for productMapper.toEntity().
        // Since productMapper is a spy, its real mapping logic
        // executes and ignores the client-supplied ID.

        // Act: Execute the actual service method.
        Product result = service.createProduct(input);

        // Assert: Verify that the returned product retains the input name.
        assertThat(result.getName()).isEqualTo("Mascara");

        // Mockito also records interactions with spies.
        // Verify that the service invoked the mapper exactly once
        // with the supplied input DTO.
        verify(productMapper).toEntity(input);

        //Mockito mocks record method invocations when they happen, allowing us to inspect them later.using verify and ArgumentCaptor

        // Create an ArgumentCaptor to inspect the product passed to the repository during the service method execution.
        //ArgumentCaptor captures the object reference, not a snapshot of its state at the time of invocation.
        // The timestamp assertions verify their state when inspected, assuming the service does not modify them after calling save().

        ArgumentCaptor<Product> captor =
                ArgumentCaptor.forClass(Product.class);

        // Verify that save() was called exactly once and capture its argument.
        // Mockito retrieves the recorded invocation; it does not call save() again.
        verify(productRepo).save(captor.capture());

        // Retrieve the actual product passed to the mocked repository.
        Product savedProduct = captor.getValue();

        // Verify that the client-supplied ID is ignored,
        // allowing the persistence layer to generate a new ID.
        assertThat(savedProduct.getId()).isNull();

        // Verify that both timestamps are initialized before persistence.
        assertThat(savedProduct.getCreatedAt()).isNotNull();
        assertThat(savedProduct.getLastUpdatedAt()).isNotNull();
    }


    @Test
    void searchProducts_onlyMinPrice_filtersByMinPrice() {
        Pageable pageable = PageRequest.of(0, 10);

        service.getProductsInPriceRange(new BigDecimal("100"), null, pageable);

        verify(productRepo).findByPriceBetweenAndState(eq(new BigDecimal("100")), any(BigDecimal.class),
                eq(State.ACTIVE), eq(pageable));
    }

}