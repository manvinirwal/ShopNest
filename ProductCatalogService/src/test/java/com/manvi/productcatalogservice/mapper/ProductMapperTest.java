package com.manvi.productcatalogservice.mapper;

import com.manvi.productcatalogservice.dto.CategoryDto;
import com.manvi.productcatalogservice.dto.ProductDto;
import com.manvi.productcatalogservice.model.Category;
import com.manvi.productcatalogservice.model.Product;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.AssertionsForClassTypes.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;

class ProductMapperTest {

    private static final UUID PRODUCT_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");



    private ProductMapper mapper;



    @BeforeEach
    void setUp() {

        mapper = new ProductMapper();

    }



    @Test
    @DisplayName("toDto copies the fields and the category")
    void toDto_product_copiesFieldsAndCategory() {

        Category category = new Category();

        category.setName("beauty");

        Product product = new Product();

        product.setId(PRODUCT_ID);

        product.setName("Mascara");

        product.setPrice(new BigDecimal("9.99"));

        product.setCategory(category);



        ProductDto dto = mapper.toDto(product);



        assertThat(dto.getId()).isEqualTo(PRODUCT_ID);

        assertThat(dto.getName()).isEqualTo("Mascara");

        assertThat(dto.getPrice()).isEqualTo(new BigDecimal("9.99"));

        assertThat(dto.getCategory().getName()).isEqualTo("beauty");

    }



    @Test

    void toDto_noCategory_keepsCategoryNull() {

        Product product = new Product();

        product.setName("Mascara");



        ProductDto dto = mapper.toDto(product);



        assertThat(dto.getCategory()).isNull();

    }



    @Test

    void toDto_nullProduct_returnsNull() {

        assertThat(mapper.toDto(null)).isNull();

    }



    @Test

    void toEntity_dto_copiesFieldsAndCategory() {

        CategoryDto categoryDto = new CategoryDto();

        categoryDto.setName("home");

        ProductDto dto = new ProductDto();

        dto.setName("Desk Lamp");

        dto.setPrice(new BigDecimal("499.50"));

        dto.setCategory(categoryDto);



        Product product = mapper.toEntity(dto);



        assertThat(product.getName()).isEqualTo("Desk Lamp");

        assertThat(product.getPrice()).isEqualTo(new BigDecimal("499.50"));

        assertThat(product.getCategory().getName()).isEqualTo("home");

    }
    @Test
    public void whenOnlyPricePatched_thenOnlyPriceChanges() {
        Product product = new Product();

        product.setName("Mascara");
        product.setPrice(new BigDecimal("9.99"));
        product.setDescription("Volumizing");
        product.setImageUrl("http://img/1.png");

        ProductDto patch = new ProductDto();
        patch.setPrice(new BigDecimal("5.00"));

        Product updated = mapper.applyPatch(product, patch);

        assertEquals(new BigDecimal("5.00"), updated.getPrice());
        assertEquals("Mascara", updated.getName());
        assertEquals("Volumizing", updated.getDescription());
        assertEquals("http://img/1.png", updated.getImageUrl());
    }

    @Test
    public void whenPatchHasNoFields_thenProductUnchanged() {
        Product product = new Product();


        product.setName("Mascara");
        product.setPrice(new BigDecimal("9.99"));
        product.setDescription("Volumizing");
        product.setImageUrl("http://img/1.png");
        Category category = new Category();
        category.setName("beauty");
        product.setCategory(category);

        Product updated = mapper.applyPatch(product, new ProductDto());

        assertEquals("Mascara", updated.getName());
        assertEquals(new BigDecimal("9.99"), updated.getPrice());
        assertEquals("Volumizing", updated.getDescription());
        assertEquals("http://img/1.png", updated.getImageUrl());
        assertEquals("beauty", updated.getCategory().getName());
    }

    @Test
    public void whenAllScalarFieldsPatched_thenAllAreApplied() {
        Product product = new Product();

        product.setName("Mascara");
        product.setPrice(new BigDecimal("9.99"));
        product.setDescription("Volumizing");
        product.setImageUrl("http://img/1.png");

        ProductDto patch = new ProductDto();
        patch.setName("Lipstick");
        patch.setPrice(new BigDecimal("12.50"));
        patch.setDescription("Matte");
        patch.setImageUrl("http://img/2.png");

        Product updated = mapper.applyPatch(product, patch);

        assertEquals("Lipstick", updated.getName());
        assertEquals(new BigDecimal("12.50"), updated.getPrice());
        assertEquals("Matte", updated.getDescription());
        assertEquals("http://img/2.png", updated.getImageUrl());
    }

    @Test
    public void whenPatchIsNull_thenExistingProductIsReturnedUnchanged() {
        Product product = new Product();
        product.setName("Mascara");

        Product updated = mapper.applyPatch(product, null);

        assertEquals("Mascara", updated.getName());
    }

    @Test
    public void toEntity_withoutCategory_keepsCategoryNull() {
        ProductDto dto = new ProductDto();
        dto.setName("Desk Lamp");

        Product product = mapper.toEntity(dto);

        assertEquals("Desk Lamp", product.getName());
        assertEquals(null, product.getCategory());
    }

    @Test
    public void toDto_copiesDescriptionAndImageUrl() {
        Product product = new Product();
        product.setDescription("Volumizing mascara");
        product.setImageUrl("http://img/1.png");

        ProductDto dto = mapper.toDto(product);

        assertEquals("Volumizing mascara", dto.getDescription());
        assertEquals("http://img/1.png", dto.getImageUrl());
    }

    @Test
    public void whenCategoryNotPatched_thenExistingCategoryIsPreserved() {
        Product product = new Product();

        product.setName("Mascara");
        Category category = new Category();
        category.setName("beauty");
        product.setCategory(category);

        ProductDto patch = new ProductDto();
        patch.setName("Lipstick");

        Product updated = mapper.applyPatch(product, patch);

        assertEquals("Lipstick", updated.getName());
        assertEquals("beauty", updated.getCategory().getName());
    }

}
