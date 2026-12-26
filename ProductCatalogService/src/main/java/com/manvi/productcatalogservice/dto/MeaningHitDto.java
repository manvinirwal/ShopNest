package com.manvi.productcatalogservice.dto;



/**
 * Response DTO representing an individual product search result.
 *
 * Used by MeaningSearchService to return products ranked by
 * semantic similarity to the customer's search query.
 *
 * @param name  name of the matched product
 * @param score cosine similarity between the query embedding
 *              and the product embedding, typically between -1 and 1.
 *              Higher scores generally indicate greater semantic relevance.
 *              Null when falling back to traditional keyword search,
 *              because cosine similarity is not calculated.
 */
public record MeaningHitDto(String name, Double score) {
}