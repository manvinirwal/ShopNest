package com.manvi.productcatalogservice.Controller;

import com.manvi.productcatalogservice.dto.MeaningHitDto;
import com.manvi.productcatalogservice.dto.ProductDto;
import com.manvi.productcatalogservice.dto.SearchRequestDto;
import com.manvi.productcatalogservice.mapper.ProductMapper;
import com.manvi.productcatalogservice.service.IProductService;
import com.manvi.productcatalogservice.service.MeaningSearchService;
import com.manvi.productcatalogservice.service.SearchService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PagedModel;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;


@RestController
@RequestMapping("/products/search")
@RequiredArgsConstructor
public class SearchController {

    private final SearchService searchService;
    private final ProductMapper productMapper;
    private  final MeaningSearchService meaningSearchService;
    private final IProductService productService;


   //If you pass page and size inside the POST JSON body, Spring will not automatically use them to construct the Pageable parameter so we did not use Pageable as method paramter

    //Spring Data provides built-in support for resolving Pageable directly from URL query parameters.(in case of both POST and GET)
    @PostMapping
    public PagedModel<ProductDto> searchByBody(@RequestBody SearchRequestDto request) {
        return new PagedModel<>(searchService.search(request).map(productMapper::toDto));
    }

    @GetMapping
    public PagedModel<ProductDto> searchByAddress(SearchRequestDto request) {
        return new PagedModel<>(searchService.search(request).map(productMapper::toDto));
    }

    @GetMapping("/meaning")
    public List<MeaningHitDto> meaning(@RequestParam String query) {
        return meaningSearchService.search(query, 5);
    }

    //GET http://localhost:8080/products/search/price-range?minPrice=100&maxPrice=1000&page=0&size=10&sort=price,asc
    @GetMapping("/price-range")
    public PagedModel<ProductDto> getProductsInPriceRange(
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice,
            Pageable pageable) {

        Page<ProductDto> products = productService
                .getProductsInPriceRange(minPrice,maxPrice,pageable)
                .map(x -> productMapper.toDto(x));

        return new PagedModel<>(products);

    }





}
