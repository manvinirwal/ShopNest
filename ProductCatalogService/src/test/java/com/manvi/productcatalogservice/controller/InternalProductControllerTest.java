package com.manvi.productcatalogservice.controller;

import com.manvi.productcatalogservice.Controller.InternalProductController;
import com.manvi.productcatalogservice.service.ProductImportService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class InternalProductControllerTest {

    @Test
    void importProducts_returnsImportedCount() {
        ProductImportService importService = mock(ProductImportService.class);
        InternalProductController controller = new InternalProductController(importService);
        when(importService.importProducts()).thenReturn(3);

        ResponseEntity<String> response = controller.importProducts();

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isEqualTo("Imported 3 products");
    }
}
