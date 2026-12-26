package com.manvi.productcatalogservice.Controller;

import com.manvi.productcatalogservice.dto.MeaningHitDto;
import com.manvi.productcatalogservice.dto.ProductDto;
import com.manvi.productcatalogservice.dto.SearchRequestDto;
import com.manvi.productcatalogservice.mapper.ProductMapper;
import com.manvi.productcatalogservice.service.MeaningSearchService;
import com.manvi.productcatalogservice.service.SearchService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PagedModel;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Set;

@RestController
@RequestMapping("/products/search")
@RequiredArgsConstructor
public class SearchController {

    private final SearchService searchService;
    private final ProductMapper productMapper;
    private  final MeaningSearchService meaningSearchService;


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





}
