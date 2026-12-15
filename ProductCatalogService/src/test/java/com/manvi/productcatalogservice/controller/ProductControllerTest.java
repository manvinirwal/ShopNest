package com.manvi.productcatalogservice.controller;

import com.manvi.productcatalogservice.Controller.ProductController;
import com.manvi.productcatalogservice.client.AuthClient;
import com.manvi.productcatalogservice.mapper.ProductMapper;
import com.manvi.productcatalogservice.model.Product;
import com.manvi.productcatalogservice.service.IProductService;
import com.manvi.productcatalogservice.service.PitchService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.UUID;

import static org.mockito.Mockito.*;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@WebMvcTest(ProductController.class)
@Import(ProductMapper.class)
// the mapper is our own small class, so we keep it real and do not mock it.
class ProductControllerTest {

    @Autowired
    private MockMvc mockMvc;


    // MockitoBean not Mock as we are not builiing ProductController on our own ..swe cannot write @InjectMocks
    // MockitoBean means spring will create mock bean of all thse and inject in ProductController

    @MockitoBean
    private IProductService productService;

  // controller need it
    @MockitoBean
    private PitchService pitchService;


    //AuthClient: a filter is part of the web part.
    // TokenCheckFilter is started and asks for AuthClient. Without this mock, the error names tokenCheckFilter.
    @MockitoBean
    private AuthClient authClient;


    @Test
    void getProductById_unknownId_returns404() throws Exception {

        //We gave the mock no answer, so the mock service answers null for the product, and our controller turns null into a 404.
        mockMvc.perform(get("/products/{id}", UUID.randomUUID()))
                .andExpect(status().isNotFound());
    }



    @Test
    void getProductById_existingProduct_returns200AndTheJson() throws Exception {
        UUID id = UUID.randomUUID();
        Product product = new Product();
        product.setId(id);
        product.setName("Mascara");
        product.setPrice(new BigDecimal("9.99"));
        when(productService.getProductById(id)).thenReturn(product);

        mockMvc.perform(get("/products/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.name").value("Mascara"))
                .andExpect(jsonPath("$.price").value(9.99));

        //jsonPath("$.name"): $ is the whole JSON and .name is one field. We check the real JSON that the real controller and the real mapper made.

    }

    //  The \" is used to escape double quotes inside a Java string.
    @Test
    void createProduct_noToken_returns401AndNothingIsSaved() throws Exception {
        // Arrange and Act: Simulate an HTTP POST request using MockMvc.
        // No Authorization header is provided, representing
        // an unauthenticated client.

        mockMvc.perform(post("/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Mascara\"}"))
                .andExpect(status().isUnauthorized());

        //Who sent that 401? The real TokenCheckFilter, before the request reached the controller.
        // Verify request getting rejected at filter level itself.

        // Mockito records all interactions with the mocked productService.
        // never() is equivalent to times(0).
        // any() matches any argument passed to createProduct().
        // This ensures that product creation logic is never executed.
        verify(productService, never()).createProduct(any());
    }





}
