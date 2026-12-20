package com.manvi.productcatalogservice.controller;

import com.manvi.productcatalogservice.Controller.ProductController;
import com.manvi.productcatalogservice.dto.ProductDto;
import com.manvi.productcatalogservice.mapper.ProductMapper;
import com.manvi.productcatalogservice.model.Product;
import com.manvi.productcatalogservice.security.SecurityConfig;
import com.manvi.productcatalogservice.service.IProductService;
import com.manvi.productcatalogservice.service.PitchService;
import com.manvi.productcatalogservice.support.TestJwtSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.*;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

@WebMvcTest(ProductController.class)
@Import({ProductMapper.class, SecurityConfig.class, ServletWebSecurityAutoConfiguration.class})
// the mapper is our own small class, so we keep it real and do not mock it.
class ProductControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private IProductService productService;

    @MockitoBean
    private PitchService pitchService;

    @DynamicPropertySource
    static void authProperties(DynamicPropertyRegistry registry) {
        registry.add("shopnest.auth.jwk-set-uri", TestJwtSupport::jwksUrl);
        registry.add("shopnest.auth.issuer", () -> TestJwtSupport.ISSUER);
        registry.add("shopnest.auth.audience", () -> TestJwtSupport.AUDIENCE);
    }

    @Test
    void getAllProducts_returns200AndTheList() throws Exception {
        Product product = new Product();
        UUID id = UUID.randomUUID();
        product.setId(id);
        product.setName("Mascara");
        product.setPrice(new BigDecimal("9.99"));
        when(productService.getAllProducts()).thenReturn(List.of(product));

        mockMvc.perform(get("/products"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(id.toString()))
                .andExpect(jsonPath("$[0].name").value("Mascara"))
                .andExpect(jsonPath("$[0].price").value(9.99));
    }

    @Test
    void createProduct_withToken_returns201AndTheJson() throws Exception {
        UUID id = UUID.randomUUID();
        Product created = new Product();
        created.setId(id);
        created.setName("Mascara");
        created.setPrice(new BigDecimal("9.99"));
        when(productService.createProduct(any(ProductDto.class))).thenReturn(created);

        mockMvc.perform(post("/products")
                        .header("Authorization", bearer("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Mascara\",\"price\":9.99}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.name").value("Mascara"))
                .andExpect(jsonPath("$.price").value(9.99));
    }

    @Test
    void deleteProduct_nonAdmin_returns403() throws Exception {
        UUID id = UUID.randomUUID();

        mockMvc.perform(delete("/products/{id}", id)
                        .header("Authorization", bearer("USER")))
                .andExpect(status().isForbidden());

        verify(productService, never()).deleteProductById(any());
    }

    @Test
    void deleteProduct_noToken_returns401() throws Exception {
        UUID id = UUID.randomUUID();

        mockMvc.perform(delete("/products/{id}", id))
                .andExpect(status().isUnauthorized());

        verify(productService, never()).deleteProductById(any());
    }

    @Test
    void updateProduct_noToken_returns401() throws Exception {
        mockMvc.perform(put("/products/{id}", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"New Mascara\"}"))
                .andExpect(status().isUnauthorized());

        verify(productService, never()).updateProduct(any(), any());
    }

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

        //Who sent that 401? The resource server's bearer-token filter, before the request reached the controller.
        // Verify request getting rejected at filter level itself.

        // Mockito records all interactions with the mocked productService.
        // never() is equivalent to times(0).
        // any() matches any argument passed to createProduct().
        // This ensures that product creation logic is never executed.
        verify(productService, never()).createProduct(any());
    }

    @Test
    void updateProduct_knownId_returns200AndTheJson() throws Exception {
        UUID id = UUID.randomUUID();
        Product updatedProduct = new Product();
        updatedProduct.setId(id);
        updatedProduct.setName("New Mascara");
        updatedProduct.setPrice(new BigDecimal("12.50"));
        when(productService.updateProduct(eq(id), any(ProductDto.class))).thenReturn(updatedProduct);

        mockMvc.perform(put("/products/{id}", id)
                        .header("Authorization", bearer("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"New Mascara\",\"price\":12.50}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.name").value("New Mascara"))
                .andExpect(jsonPath("$.price").value(12.50));
    }

    @Test
    void updateProduct_unknownId_returns404() throws Exception {
        UUID id = UUID.randomUUID();
        when(productService.updateProduct(eq(id), any(ProductDto.class))).thenReturn(null);

        mockMvc.perform(put("/products/{id}", id)
                        .header("Authorization", bearer("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"New Mascara\",\"price\":12.50}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void patchProduct_knownId_returns200AndTheJson() throws Exception {
        UUID id = UUID.randomUUID();
        Product patchedProduct = new Product();
        patchedProduct.setId(id);
        patchedProduct.setName("Patched Mascara");
        patchedProduct.setPrice(new BigDecimal("9.99"));
        when(productService.patchProduct(eq(id), any(ProductDto.class))).thenReturn(patchedProduct);

        mockMvc.perform(patch("/products/{id}", id)
                        .header("Authorization", bearer("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Patched Mascara\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.name").value("Patched Mascara"))
                .andExpect(jsonPath("$.price").value(9.99));
    }

    @Test
    void patchProduct_unknownId_returns404() throws Exception {
        UUID id = UUID.randomUUID();
        when(productService.patchProduct(eq(id), any(ProductDto.class))).thenReturn(null);

        mockMvc.perform(patch("/products/{id}", id)
                        .header("Authorization", bearer("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Patched Mascara\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void deleteProduct_adminAndKnownId_returns204() throws Exception {
        UUID id = UUID.randomUUID();
        when(productService.deleteProductById(id)).thenReturn(true);

        mockMvc.perform(delete("/products/{id}", id)
                        .header("Authorization", bearer("ADMIN")))
                .andExpect(status().isNoContent());
    }

    @Test
    void deleteProduct_adminAndUnknownId_returns404() throws Exception {
        UUID id = UUID.randomUUID();
        when(productService.deleteProductById(id)).thenReturn(false);

        mockMvc.perform(delete("/products/{id}", id)
                        .header("Authorization", bearer("ADMIN")))
                .andExpect(status().isNotFound());
    }

    @Test
    void generatePitch_knownProduct_returns200AndTheNotification() throws Exception {
        UUID id = UUID.randomUUID();
        Product product = new Product();
        product.setId(id);
        product.setName("Mascara");
        product.setPrice(new BigDecimal("9.99"));
        when(productService.getProductById(id)).thenReturn(product);
        when(pitchService.generatePitch(product)).thenReturn("New arrival: Mascara for just $9.99. Check it out!");

        mockMvc.perform(get("/products/{id}/pitch", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.pitch").value("New arrival: Mascara for just $9.99. Check it out!"));
    }

    @Test
    void generatePitch_unknownProduct_returns404() throws Exception {
        mockMvc.perform(get("/products/{id}/pitch", UUID.randomUUID()))
                .andExpect(status().isNotFound());
    }

    @Test
    void getProductsInPriceRange_minPrice_returns200AndPageWithProduct() throws Exception {
        UUID id = UUID.randomUUID();
        Product product = new Product();
        product.setId(id);
        product.setName("Lamp");
        product.setPrice(new BigDecimal("150.00"));
        when(productService.getProductsInPriceRange(eq(new BigDecimal("100")), isNull(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(product)));

        mockMvc.perform(get("/products/search").param("minPrice", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(id.toString()))
                .andExpect(jsonPath("$.content[0].name").value("Lamp"));
    }

    private static String bearer(String role) {
        return "Bearer " + TestJwtSupport.token(role);
    }
}

// Previous ProductControllerTest (kept for reference, disabled after OAuth2 resource-server migration)
/*
package com.manvi.productcatalogservice.controller;

import com.manvi.productcatalogservice.Controller.ProductController;
import com.manvi.productcatalogservice.client.AuthClient;
import com.manvi.productcatalogservice.dto.AuthUserDto;
import com.manvi.productcatalogservice.dto.ProductDto;
import com.manvi.productcatalogservice.mapper.ProductMapper;
import com.manvi.productcatalogservice.model.Product;
import com.manvi.productcatalogservice.service.IProductService;
import com.manvi.productcatalogservice.service.PitchService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.*;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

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
    void getAllProducts_returns200AndTheList() throws Exception {
        Product product = new Product();
        UUID id = UUID.randomUUID();
        product.setId(id);
        product.setName("Mascara");
        product.setPrice(new BigDecimal("9.99"));
        when(productService.getAllProducts()).thenReturn(List.of(product));

        mockMvc.perform(get("/products"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(id.toString()))
                .andExpect(jsonPath("$[0].name").value("Mascara"))
                .andExpect(jsonPath("$[0].price").value(9.99));
    }

    @Test
    void createProduct_withToken_returns201AndTheJson() throws Exception {
        UUID id = UUID.randomUUID();
        Product created = new Product();
        created.setId(id);
        created.setName("Mascara");
        created.setPrice(new BigDecimal("9.99"));
        when(authClient.validateToken("Bearer abc")).thenReturn(userWithRole("USER"));
        when(productService.createProduct(any(ProductDto.class))).thenReturn(created);

        mockMvc.perform(post("/products")
                        .header("Authorization", "Bearer abc")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Mascara\",\"price\":9.99}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.name").value("Mascara"))
                .andExpect(jsonPath("$.price").value(9.99));
    }

    @Test
    void deleteProduct_nonAdmin_returns403() throws Exception {
        UUID id = UUID.randomUUID();
        when(authClient.validateToken("Bearer abc")).thenReturn(userWithRole("USER"));

        mockMvc.perform(delete("/products/{id}", id)
                        .header("Authorization", "Bearer abc"))
                .andExpect(status().isForbidden());

        verify(productService, never()).deleteProductById(any());
    }

    @Test
    void updateProduct_noToken_returns401() throws Exception {
        mockMvc.perform(put("/products/{id}", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"New Mascara\"}"))
                .andExpect(status().isUnauthorized());

        verify(productService, never()).updateProduct(any(), any());
    }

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

    @Test
    void updateProduct_knownId_returns200AndTheJson() throws Exception {
        UUID id = UUID.randomUUID();
        Product updatedProduct = new Product();
        updatedProduct.setId(id);
        updatedProduct.setName("New Mascara");
        updatedProduct.setPrice(new BigDecimal("12.50"));
        when(authClient.validateToken("Bearer abc")).thenReturn(userWithRole("USER"));
        when(productService.updateProduct(eq(id), any(ProductDto.class))).thenReturn(updatedProduct);

        mockMvc.perform(put("/products/{id}", id)
                        .header("Authorization", "Bearer abc")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"New Mascara\",\"price\":12.50}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.name").value("New Mascara"))
                .andExpect(jsonPath("$.price").value(12.50));
    }

    @Test
    void updateProduct_unknownId_returns404() throws Exception {
        UUID id = UUID.randomUUID();
        when(authClient.validateToken("Bearer abc")).thenReturn(userWithRole("USER"));
        when(productService.updateProduct(eq(id), any(ProductDto.class))).thenReturn(null);

        mockMvc.perform(put("/products/{id}", id)
                        .header("Authorization", "Bearer abc")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"New Mascara\",\"price\":12.50}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void patchProduct_knownId_returns200AndTheJson() throws Exception {
        UUID id = UUID.randomUUID();
        Product patchedProduct = new Product();
        patchedProduct.setId(id);
        patchedProduct.setName("Patched Mascara");
        patchedProduct.setPrice(new BigDecimal("9.99"));
        when(authClient.validateToken("Bearer abc")).thenReturn(userWithRole("USER"));
        when(productService.patchProduct(eq(id), any(ProductDto.class))).thenReturn(patchedProduct);

        mockMvc.perform(patch("/products/{id}", id)
                        .header("Authorization", "Bearer abc")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Patched Mascara\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.name").value("Patched Mascara"))
                .andExpect(jsonPath("$.price").value(9.99));
    }

    @Test
    void patchProduct_unknownId_returns404() throws Exception {
        UUID id = UUID.randomUUID();
        when(authClient.validateToken("Bearer abc")).thenReturn(userWithRole("USER"));
        when(productService.patchProduct(eq(id), any(ProductDto.class))).thenReturn(null);

        mockMvc.perform(patch("/products/{id}", id)
                        .header("Authorization", "Bearer abc")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Patched Mascara\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void deleteProduct_adminAndKnownId_returns204() throws Exception {
        UUID id = UUID.randomUUID();
        when(authClient.validateToken("Bearer abc")).thenReturn(userWithRole("ADMIN"));
        when(productService.deleteProductById(id)).thenReturn(true);

        mockMvc.perform(delete("/products/{id}", id)
                        .header("Authorization", "Bearer abc"))
                .andExpect(status().isNoContent());
    }

    @Test
    void deleteProduct_adminAndUnknownId_returns404() throws Exception {
        UUID id = UUID.randomUUID();
        when(authClient.validateToken("Bearer abc")).thenReturn(userWithRole("ADMIN"));
        when(productService.deleteProductById(id)).thenReturn(false);

        mockMvc.perform(delete("/products/{id}", id)
                        .header("Authorization", "Bearer abc"))
                .andExpect(status().isNotFound());
    }

    @Test
    void generatePitch_knownProduct_returns200AndTheNotification() throws Exception {
        UUID id = UUID.randomUUID();
        Product product = new Product();
        product.setId(id);
        product.setName("Mascara");
        product.setPrice(new BigDecimal("9.99"));
        when(productService.getProductById(id)).thenReturn(product);
        when(pitchService.generatePitch(product)).thenReturn("New arrival: Mascara for just $9.99. Check it out!");

        mockMvc.perform(get("/products/{id}/pitch", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.pitch").value("New arrival: Mascara for just $9.99. Check it out!"));
    }

    @Test
    void generatePitch_unknownProduct_returns404() throws Exception {
        mockMvc.perform(get("/products/{id}/pitch", UUID.randomUUID()))
                .andExpect(status().isNotFound());
    }

    @Test
    void getProductsInPriceRange_minPrice_returns200AndPageWithProduct() throws Exception {
        UUID id = UUID.randomUUID();
        Product product = new Product();
        product.setId(id);
        product.setName("Lamp");
        product.setPrice(new BigDecimal("150.00"));
        when(productService.getProductsInPriceRange(eq(new BigDecimal("100")), isNull(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(product)));

        mockMvc.perform(get("/products/search").param("minPrice", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(id.toString()))
                .andExpect(jsonPath("$.content[0].name").value("Lamp"));
    }

    private AuthUserDto userWithRole(String role) {
        AuthUserDto user = new AuthUserDto();
        user.setEmail("test@example.com");
        user.setRole(role);
        return user;
    }

}
*/
