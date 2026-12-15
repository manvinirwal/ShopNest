package com.manvi.productcatalogservice.service;

import com.manvi.productcatalogservice.dto.CategoryDto;
import com.manvi.productcatalogservice.dto.ProductDto;
import com.manvi.productcatalogservice.mapper.ProductMapper;
import com.manvi.productcatalogservice.model.Category;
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
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.UUID;


import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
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

    @Test
    void getAllProducts_returnsEmptyList() {
        assertThat(service.getAllProducts()).isEmpty();
    }

    @Test
    void getProductById_whenActiveProductExists_returnsIt() {
        UUID id = UUID.randomUUID();
        Product product = new Product();
        product.setId(id);
        when(productRepo.findByIdAndState(id, State.ACTIVE)).thenReturn(Optional.of(product));

        Product result = service.getProductById(id);

        assertThat(result).isSameAs(product);
    }

    @Test
    void getProductById_whenMissing_returnsNull() {
        UUID id = UUID.randomUUID();
        when(productRepo.findByIdAndState(id, State.ACTIVE)).thenReturn(Optional.empty());

        assertThat(service.getProductById(id)).isNull();
    }

    @Test
    void deleteProductById_whenMissing_returnsFalseAndDoesNotSave() {
        UUID id = UUID.randomUUID();
        when(productRepo.findById(id)).thenReturn(Optional.empty());

        boolean deleted = service.deleteProductById(id);

        assertThat(deleted).isFalse();
        verify(productRepo, never()).save(any(Product.class));
    }

    @Test
    void deleteProductById_whenPresent_softDeletesAndReturnsTrue() {
        UUID id = UUID.randomUUID();
        Product product = new Product();
        product.setId(id);
        product.setState(State.ACTIVE);
        when(productRepo.findById(id)).thenReturn(Optional.of(product));
        when(productRepo.save(product)).thenReturn(product);

        boolean deleted = service.deleteProductById(id);

        assertThat(deleted).isTrue();
        assertThat(product.getState()).isEqualTo(State.INACTIVE);
        assertThat(product.getLastUpdatedAt()).isNotNull();
        verify(productRepo).save(product);
    }

    @Test
    void createProduct_withExistingCategory_usesExistingCategory() {
        Category existingCategory = new Category();
        existingCategory.setId(UUID.randomUUID());
        existingCategory.setName("beauty");
        existingCategory.setDescription("Beauty products");

        ProductDto input = new ProductDto();
        input.setName("Mascara");
        CategoryDto categoryDto = new CategoryDto();
        categoryDto.setName("beauty");
        input.setCategory(categoryDto);

        when(categoryRepo.findByName("beauty")).thenReturn(Optional.of(existingCategory));
        when(productRepo.save(any(Product.class))).thenAnswer(call -> call.getArgument(0));

        Product result = service.createProduct(input);

        assertThat(result.getCategory()).isSameAs(existingCategory);
        assertThat(result.getState()).isEqualTo(State.ACTIVE);
    }

    @Test
    void createProduct_withNewCategory_preparesCategoryForPersistence() {
        ProductDto input = new ProductDto();
        input.setName("Lamp");
        CategoryDto categoryDto = new CategoryDto();
        categoryDto.setName("home");
        categoryDto.setDescription("Home products");
        input.setCategory(categoryDto);

        when(categoryRepo.findByName("home")).thenReturn(Optional.empty());
        when(productRepo.save(any(Product.class))).thenAnswer(call -> call.getArgument(0));

        Product result = service.createProduct(input);

        assertThat(result.getCategory()).isNotNull();
        assertThat(result.getCategory().getName()).isEqualTo("home");
        assertThat(result.getCategory().getDescription()).isEqualTo("Home products");
        assertThat(result.getCategory().getId()).isNull();
        assertThat(result.getCategory().getCreatedAt()).isNotNull();
        assertThat(result.getCategory().getLastUpdatedAt()).isNotNull();
    }

    @Test
    void updateProduct_whenMissing_returnsNullAndDoesNotSave() {
        UUID id = UUID.randomUUID();
        when(productRepo.findById(id)).thenReturn(Optional.empty());

        Product result = service.updateProduct(id, new ProductDto());

        assertThat(result).isNull();
        verify(productRepo, never()).save(any(Product.class));
    }

    @Test
    void updateProduct_whenPresent_copiesFieldsAndResolvesCategory() {
        UUID id = UUID.randomUUID();
        Product existing = new Product();
        existing.setId(id);
        existing.setName("Old");
        existing.setDescription("Old description");
        existing.setPrice(new BigDecimal("1.00"));
        existing.setImageUrl("http://old");
        existing.setState(State.ACTIVE);

        Category existingCategory = new Category();
        existingCategory.setName("beauty");

        ProductDto input = new ProductDto();
        input.setName("New");
        input.setDescription("New description");
        input.setPrice(new BigDecimal("12.50"));
        input.setImageUrl("http://new");
        CategoryDto categoryDto = new CategoryDto();
        categoryDto.setName("beauty");
        categoryDto.setDescription("Beauty products");
        input.setCategory(categoryDto);

        when(productRepo.findById(id)).thenReturn(Optional.of(existing));
        when(categoryRepo.findByName("beauty")).thenReturn(Optional.of(existingCategory));
        when(productRepo.save(existing)).thenReturn(existing);

        Product result = service.updateProduct(id, input);

        assertThat(result).isSameAs(existing);
        assertThat(result.getName()).isEqualTo("New");
        assertThat(result.getDescription()).isEqualTo("New description");
        assertThat(result.getPrice()).isEqualTo(new BigDecimal("12.50"));
        assertThat(result.getImageUrl()).isEqualTo("http://new");
        assertThat(result.getCategory()).isSameAs(existingCategory);
        assertThat(result.getLastUpdatedAt()).isNotNull();
    }

    @Test
    void updateProduct_withoutCategory_keepsExistingCategory() {
        UUID id = UUID.randomUUID();
        Category existingCategory = new Category();
        existingCategory.setName("beauty");
        Product existing = new Product();
        existing.setId(id);
        existing.setCategory(existingCategory);

        ProductDto input = new ProductDto();
        input.setName("New");

        when(productRepo.findById(id)).thenReturn(Optional.of(existing));
        when(productRepo.save(existing)).thenReturn(existing);

        Product result = service.updateProduct(id, input);

        assertThat(result.getCategory()).isSameAs(existingCategory);
        verify(categoryRepo, never()).findByName(any());
    }

    @Test
    void patchProduct_whenMissing_returnsNullAndDoesNotSave() {
        UUID id = UUID.randomUUID();
        when(productRepo.findByIdAndState(id, State.ACTIVE)).thenReturn(Optional.empty());

        Product result = service.patchProduct(id, new ProductDto());

        assertThat(result).isNull();
        verify(productRepo, never()).save(any(Product.class));
    }

    @Test
    void patchProduct_withoutCategoryPatch_keepsExistingCategory() {
        UUID id = UUID.randomUUID();
        Category existingCategory = new Category();
        existingCategory.setName("beauty");
        Product existing = new Product();
        existing.setId(id);
        existing.setName("Mascara");
        existing.setCategory(existingCategory);

        ProductDto patch = new ProductDto();
        patch.setName("Lipstick");

        when(productRepo.findByIdAndState(id, State.ACTIVE)).thenReturn(Optional.of(existing));
        when(productRepo.save(existing)).thenReturn(existing);

        Product result = service.patchProduct(id, patch);

        assertThat(result.getName()).isEqualTo("Lipstick");
        assertThat(result.getCategory()).isSameAs(existingCategory);
        assertThat(result.getLastUpdatedAt()).isNotNull();
    }

    @Test
    void patchProduct_withCategoryPatch_resolvesExistingCategory() {
        UUID id = UUID.randomUUID();
        Product existing = new Product();
        existing.setId(id);

        Category existingCategory = new Category();
        existingCategory.setName("beauty");

        CategoryDto categoryDto = new CategoryDto();
        categoryDto.setName("beauty");
        categoryDto.setDescription("Beauty products");

        ProductDto patch = new ProductDto();
        patch.setCategory(categoryDto);

        when(productRepo.findByIdAndState(id, State.ACTIVE)).thenReturn(Optional.of(existing));
        when(categoryRepo.findByName("beauty")).thenReturn(Optional.of(existingCategory));
        when(productRepo.save(existing)).thenReturn(existing);

        Product result = service.patchProduct(id, patch);

        assertThat(result.getCategory()).isSameAs(existingCategory);
    }

    @Test
    void patchProduct_withCategoryWithoutName_keepsExistingCategory() {
        UUID id = UUID.randomUUID();
        Category existingCategory = new Category();
        existingCategory.setName("beauty");
        Product existing = new Product();
        existing.setId(id);
        existing.setCategory(existingCategory);

        ProductDto patch = new ProductDto();
        patch.setCategory(new CategoryDto());

        when(productRepo.findByIdAndState(id, State.ACTIVE)).thenReturn(Optional.of(existing));
        when(productRepo.save(existing)).thenReturn(existing);

        Product result = service.patchProduct(id, patch);

        assertThat(result.getCategory()).isSameAs(existingCategory);
        verify(categoryRepo, never()).findByName(any());
    }

    @Test
    void patchProduct_withCategoryPatch_createsNewCategory() {
        UUID id = UUID.randomUUID();
        Product existing = new Product();
        existing.setId(id);

        CategoryDto categoryDto = new CategoryDto();
        categoryDto.setName("home");
        categoryDto.setDescription("Home products");

        ProductDto patch = new ProductDto();
        patch.setCategory(categoryDto);

        when(productRepo.findByIdAndState(id, State.ACTIVE)).thenReturn(Optional.of(existing));
        when(categoryRepo.findByName("home")).thenReturn(Optional.empty());
        when(productRepo.save(existing)).thenReturn(existing);

        Product result = service.patchProduct(id, patch);

        assertThat(result.getCategory()).isNotNull();
        assertThat(result.getCategory().getName()).isEqualTo("home");
        assertThat(result.getCategory().getDescription()).isEqualTo("Home products");
        assertThat(result.getCategory().getState()).isEqualTo(State.ACTIVE);
        assertThat(result.getCategory().getId()).isNull();
        assertThat(result.getCategory().getCreatedAt()).isNotNull();
    }

    @Test
    void searchProducts_noPriceBounds_returnsAllActiveProducts() {
        Pageable pageable = PageRequest.of(0, 10);
        Page<Product> expected = Page.empty();
        when(productRepo.findAllByState(State.ACTIVE, pageable)).thenReturn(expected);

        Page<Product> result = service.getProductsInPriceRange(null, null, pageable);

        assertThat(result).isSameAs(expected);
        verify(productRepo).findAllByState(State.ACTIVE, pageable);
        verify(productRepo, never()).findByPriceBetweenAndState(any(), any(), any(), any());
    }

    @Test
    void searchProducts_onlyMaxPrice_usesZeroAsMinimum() {
        Pageable pageable = PageRequest.of(0, 10);

        service.getProductsInPriceRange(null, new BigDecimal("500"), pageable);

        verify(productRepo).findByPriceBetweenAndState(eq(BigDecimal.ZERO), eq(new BigDecimal("500")),
                eq(State.ACTIVE), eq(pageable));
    }

    @Test
    void searchProducts_bothBoundsProvided_filtersByBoth() {
        Pageable pageable = PageRequest.of(0, 10);

        service.getProductsInPriceRange(new BigDecimal("100"), new BigDecimal("500"), pageable);

        verify(productRepo).findByPriceBetweenAndState(eq(new BigDecimal("100")), eq(new BigDecimal("500")),
                eq(State.ACTIVE), eq(pageable));
    }

    @Test
    void createProduct_nullCategory_savesWithNullCategory() {
        ProductDto input = new ProductDto();
        input.setName("Mascara");
        when(productRepo.save(any(Product.class))).thenAnswer(call -> call.getArgument(0));

        Product result = service.createProduct(input);

        assertThat(result.getCategory()).isNull();
        assertThat(result.getCreatedAt()).isNotNull();
        assertThat(result.getLastUpdatedAt()).isNotNull();
        assertThat(result.getState()).isEqualTo(State.ACTIVE);
    }

    @Test
    void deleteProductById_updatesLastUpdatedAt() {
        UUID id = UUID.randomUUID();
        Date oldDate = new Date(0);
        Product product = new Product();
        product.setId(id);
        product.setState(State.ACTIVE);
        product.setLastUpdatedAt(oldDate);
        when(productRepo.findById(id)).thenReturn(Optional.of(product));
        when(productRepo.save(product)).thenReturn(product);

        service.deleteProductById(id);

        assertThat(product.getLastUpdatedAt()).isAfter(oldDate);
    }

    @Test
    void createProduct_withCategoryMissingDescription_isSaved() {
        ProductDto input = new ProductDto();
        input.setName("Lamp");
        CategoryDto categoryDto = new CategoryDto();
        categoryDto.setName("home");
        input.setCategory(categoryDto);
        when(categoryRepo.findByName("home")).thenReturn(Optional.empty());
        when(productRepo.save(any(Product.class))).thenAnswer(call -> call.getArgument(0));

        Product result = service.createProduct(input);

        assertThat(result.getCategory().getDescription()).isNull();
    }

    @Test
    void updateProduct_withNewCategory_setsCategoryOnExistingProduct() {
        UUID id = UUID.randomUUID();
        Product existing = new Product();
        existing.setId(id);
        ProductDto input = new ProductDto();
        input.setName("Lamp");
        CategoryDto categoryDto = new CategoryDto();
        categoryDto.setName("home");
        input.setCategory(categoryDto);
        when(productRepo.findById(id)).thenReturn(Optional.of(existing));
        when(categoryRepo.findByName("home")).thenReturn(Optional.empty());
        when(productRepo.save(existing)).thenReturn(existing);

        Product result = service.updateProduct(id, input);

        assertThat(result.getCategory()).isNotNull();
        assertThat(result.getCategory().getName()).isEqualTo("home");
    }

    @Test
    void patchProduct_withCategoryPatchExisting_setsDescriptionFromDto() {
        UUID id = UUID.randomUUID();
        Product existing = new Product();
        existing.setId(id);
        CategoryDto categoryDto = new CategoryDto();
        categoryDto.setName("home");
        categoryDto.setDescription("Home products");
        ProductDto patch = new ProductDto();
        patch.setCategory(categoryDto);
        when(productRepo.findByIdAndState(id, State.ACTIVE)).thenReturn(Optional.of(existing));
        when(categoryRepo.findByName("home")).thenReturn(Optional.empty());
        when(productRepo.save(existing)).thenReturn(existing);

        Product result = service.patchProduct(id, patch);

        assertThat(result.getCategory().getDescription()).isEqualTo("Home products");
        assertThat(result.getCategory().getState()).isEqualTo(State.ACTIVE);
    }

}