package com.manvi.productcatalogservice.service;

import com.manvi.productcatalogservice.client.DummyJsonClient;
import com.manvi.productcatalogservice.dto.DummyJsonProductDto;
import com.manvi.productcatalogservice.dto.ProductDto;
import com.manvi.productcatalogservice.model.Category;
import com.manvi.productcatalogservice.model.Product;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;


@Service
@Qualifier
public class DummyProductService implements IProductService{


    private final DummyJsonClient dummyJsonClient;

    public DummyProductService(DummyJsonClient dummyJsonClient) {
        this.dummyJsonClient = dummyJsonClient;
    }



    @Override
    public Product getProductById(UUID id) {
        // DummyJSON addresses its products by its own numeric id, which a ShopNest UUID cannot be mapped to.
        return null;
    }

    @Override
    public Product createProduct(ProductDto productDto) {
        return null;
    }

    @Override
    public boolean deleteProductById(UUID id) {
        return false;
    }

    @Override
    public Product updateProduct(UUID id, ProductDto productDto) {
        return null;
    }

    @Override
    public Page<Product> getProductsInPriceRange(BigDecimal minPrice, BigDecimal maxPrice, Pageable pageable) {
        return null;
    }

    @Override
    public Product patchProduct(UUID id, ProductDto productDto) {
        return null;
    }

    @Override
    public List<Product> getAllProducts() {
        List<Product> products = new ArrayList<>();
        for (DummyJsonProductDto dto : dummyJsonClient.getAllProducts()) {
            products.add(from(dto));
        }
        return products;
    }

    private Product from(DummyJsonProductDto dto) {
        Product product = new Product();
        product.setName(dto.getTitle());
        product.setDescription(dto.getDescription());
        product.setPrice(dto.getPrice());
        product.setImageUrl(dto.getThumbnail());

        Category category = new Category();
        category.setName(dto.getCategory());
        product.setCategory(category);
        return product;
    }
}
