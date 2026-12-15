package com.manvi.productcatalogservice.service;

import com.manvi.productcatalogservice.dto.ProductDto;
import com.manvi.productcatalogservice.model.Category;
import com.manvi.productcatalogservice.model.Product;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProductImportServiceTest {

    @Test
    void importProducts_mapsSupplierProductsAndCreatesThem() {
        IProductService productService = mock(IProductService.class);
        IProductService supplierService = mock(IProductService.class);

        Category category = new Category();
        category.setName("beauty");
        category.setDescription("Beauty products");

        Product withCategory = new Product();
        withCategory.setName("Mascara");
        withCategory.setDescription("Volumizing");
        withCategory.setPrice(new BigDecimal("9.99"));
        withCategory.setImageUrl("http://img/1.png");
        withCategory.setCategory(category);

        Product withoutCategory = new Product();
        withoutCategory.setName("Unknown");
        withoutCategory.setPrice(new BigDecimal("1.00"));

        when(supplierService.getAllProducts()).thenReturn(List.of(withCategory, withoutCategory));

        ProductImportService importService = new ProductImportService(productService, supplierService);

        int count = importService.importProducts();

        assertThat(count).isEqualTo(2);
        ArgumentCaptor<ProductDto> captor = ArgumentCaptor.forClass(ProductDto.class);
        verify(productService, times(2)).createProduct(captor.capture());

        ProductDto first = captor.getAllValues().get(0);
        assertThat(first.getName()).isEqualTo("Mascara");
        assertThat(first.getDescription()).isEqualTo("Volumizing");
        assertThat(first.getPrice()).isEqualTo(new BigDecimal("9.99"));
        assertThat(first.getImageUrl()).isEqualTo("http://img/1.png");
        assertThat(first.getCategory().getName()).isEqualTo("beauty");
        assertThat(first.getCategory().getDescription()).isEqualTo("Beauty products");

        ProductDto second = captor.getAllValues().get(1);
        assertThat(second.getName()).isEqualTo("Unknown");
        assertThat(second.getCategory()).isNull();
    }

    @Test
    void importProducts_noSupplierProducts_returnsZero() {
        IProductService productService = mock(IProductService.class);
        IProductService supplierService = mock(IProductService.class);
        when(supplierService.getAllProducts()).thenReturn(List.of());
        ProductImportService importService = new ProductImportService(productService, supplierService);

        assertThat(importService.importProducts()).isZero();
        verify(productService, times(0)).createProduct(any());
    }
}
