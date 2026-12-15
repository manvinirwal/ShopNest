package com.manvi.productcatalogservice.service;

import com.manvi.productcatalogservice.model.Category;
import com.manvi.productcatalogservice.repository.CategoryRepository;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CategoryServiceTest {

    private final CategoryRepository categoryRepository = mock(CategoryRepository.class);
    private final CategoryService service = new CategoryService(categoryRepository);

    @Test
    void getAvgPriceForCategory_returnsRepositoryResult() {
        when(categoryRepository.findAvgPriceForCategory("beauty")).thenReturn(12.5);

        assertThat(service.getAvgPriceForCategory("beauty")).isEqualTo(12.5);
        verify(categoryRepository).findAvgPriceForCategory("beauty");
    }

    @Test
    void getAllCategories_returnsRepositoryResult() {
        Category category = new Category();
        category.setName("beauty");
        when(categoryRepository.findAll()).thenReturn(List.of(category));

        List<Category> categories = service.getAllCategories();

        assertThat(categories).containsExactly(category);
    }
}
