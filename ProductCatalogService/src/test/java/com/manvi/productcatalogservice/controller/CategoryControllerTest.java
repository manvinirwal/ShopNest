package com.manvi.productcatalogservice.controller;

import com.manvi.productcatalogservice.Controller.CategoryController;
import com.manvi.productcatalogservice.dto.CategoryDto;
import com.manvi.productcatalogservice.model.Category;
import com.manvi.productcatalogservice.service.ICategoryService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CategoryControllerTest {

    @Test
    void getAvgPriceForCategory_returnsAverage() {
        ICategoryService service = mock(ICategoryService.class);
        CategoryController controller = new CategoryController(service);
        when(service.getAvgPriceForCategory("beauty")).thenReturn(12.5);

        ResponseEntity<Double> response = controller.getAvgPriceForCategory("beauty");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isEqualTo(12.5);
    }

    @Test
    void getAllCategories_mapsEntityFieldsToDto() {
        ICategoryService service = mock(ICategoryService.class);
        CategoryController controller = new CategoryController(service);
        UUID id = UUID.randomUUID();
        Category category = new Category();
        category.setId(id);
        category.setName("beauty");
        category.setDescription("Beauty products");
        when(service.getAllCategories()).thenReturn(List.of(category));

        ResponseEntity<List<CategoryDto>> response = controller.getAllCategories();

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).hasSize(1);
        CategoryDto dto = response.getBody().get(0);
        assertThat(dto.getId()).isEqualTo(id);
        assertThat(dto.getName()).isEqualTo("beauty");
        assertThat(dto.getDescription()).isEqualTo("Beauty products");
    }
}
