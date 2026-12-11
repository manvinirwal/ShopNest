package com.manvi.productcatalogservice.service;


import com.manvi.productcatalogservice.dto.ProductDto;
import com.manvi.productcatalogservice.model.Product;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public interface IProductService {


    public List<Product> getAllProducts();
    public Product getProductById(UUID id);

    public Product createProduct(ProductDto productDto);

    public boolean deleteProductById(UUID id);

    public Product updateProduct(UUID id, ProductDto productDto);


    public Page<Product> getProductsInPriceRange(BigDecimal minPrice, BigDecimal maxPrice, Pageable pageable) ;

    public Product patchProduct(UUID id, ProductDto productDto);
}
