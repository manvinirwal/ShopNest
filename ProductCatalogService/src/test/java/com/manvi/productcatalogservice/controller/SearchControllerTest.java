package com.manvi.productcatalogservice.controller;

import com.manvi.productcatalogservice.Controller.SearchController;
import com.manvi.productcatalogservice.dto.MeaningHitDto;
import com.manvi.productcatalogservice.dto.SearchRequestDto;
import com.manvi.productcatalogservice.mapper.ProductMapper;
import com.manvi.productcatalogservice.model.Product;
import com.manvi.productcatalogservice.security.SecurityConfig;
import com.manvi.productcatalogservice.service.IProductService;
import com.manvi.productcatalogservice.service.MeaningSearchService;
import com.manvi.productcatalogservice.service.SearchService;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(SearchController.class)
@Import({ProductMapper.class, SecurityConfig.class, ServletWebSecurityAutoConfiguration.class})
class SearchControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SearchService searchService;

    @MockitoBean
    private IProductService productService;

    @MockitoBean
    private MeaningSearchService meaningSearchService;

    @DynamicPropertySource
    static void authProperties(DynamicPropertyRegistry registry) {
        registry.add("shopnest.auth.jwk-set-uri", TestJwtSupport::jwksUrl);
        registry.add("shopnest.auth.issuer", () -> TestJwtSupport.ISSUER);
        registry.add("shopnest.auth.audience", () -> TestJwtSupport.AUDIENCE);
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

        mockMvc.perform(get("/products/search/price-range").param("minPrice", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(id.toString()))
                .andExpect(jsonPath("$.content[0].name").value("Lamp"));
    }

    @Test
    void searchByAddress_queryAndMaxPrice_returns200AndMappedResults() throws Exception {
        UUID id = UUID.randomUUID();
        Product product = new Product();
        product.setId(id);
        product.setName("Lamp");
        product.setPrice(new BigDecimal("150.00"));
        when(searchService.search(any(SearchRequestDto.class)))
                .thenReturn(new PageImpl<>(List.of(product)));

        mockMvc.perform(get("/products/search")
                        .param("query", "lamp")
                        .param("maxPrice", "200"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(id.toString()))
                .andExpect(jsonPath("$.content[0].name").value("Lamp"))
                .andExpect(jsonPath("$.content[0].price").value(150.00));

        verify(searchService).search(argThat(request ->
                "lamp".equals(request.getQuery())
                        && request.getMaxPrice() != null
                        && request.getMaxPrice().compareTo(new BigDecimal("200")) == 0));
    }

    @Test
    void searchByBody_returns200AndMappedResults() throws Exception {
        UUID id = UUID.randomUUID();
        Product product = new Product();
        product.setId(id);
        product.setName("Lamp");
        product.setPrice(new BigDecimal("150.00"));
        when(searchService.search(any(SearchRequestDto.class)))
                .thenReturn(new PageImpl<>(List.of(product)));

        mockMvc.perform(post("/products/search")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"query\":\"lamp\",\"maxPrice\":300,\"page\":1,\"size\":5,\"sortBy\":\"price\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(id.toString()))
                .andExpect(jsonPath("$.content[0].name").value("Lamp"));

        verify(searchService).search(argThat(request ->
                "lamp".equals(request.getQuery())
                        && request.getMaxPrice() != null
                        && request.getMaxPrice().compareTo(new BigDecimal("300")) == 0
                        && Integer.valueOf(1).equals(request.getPage())
                        && Integer.valueOf(5).equals(request.getSize())
                        && "price".equals(request.getSortBy())));
    }

    @Test
    void meaning_returns200AndSemanticHits() throws Exception {
        when(meaningSearchService.search("lamp", 5))
                .thenReturn(List.of(new MeaningHitDto("Lamp", 0.92)));

        mockMvc.perform(get("/products/search/meaning").param("query", "lamp"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Lamp"))
                .andExpect(jsonPath("$[0].score").value(0.92));

        verify(meaningSearchService).search("lamp", 5);
    }
}
