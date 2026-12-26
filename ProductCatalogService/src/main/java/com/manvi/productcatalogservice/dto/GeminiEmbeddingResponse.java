package com.manvi.productcatalogservice.dto;

import java.util.List;

/**
 *
 * When you call batchEmbedContents, Gemini returns a JSON response with this structure:
 * {
 *     "embeddings": [
 *         {
 *             "values": [0.12, -0.03, 0.51]
 *         },
 *         {
 *             "values": [0.45, 0.21, -0.18]
 *         }
 *     ]
 * }
 * Represents the JSON response returned by Gemini's
 * batchEmbedContents API.
 *
 * Each input text produces a separate embedding vector.
 * Jackson deserializes the response into these records
 * using their automatically generated constructors.
 */
public record GeminiEmbeddingResponse(
        List<Embedding> embeddings) {

    /**
     * Represents a single embedding vector.
     *
     * Each value corresponds to one numerical dimension
     * of the embedding. Our API request specifies 768 dimensions.
     *
     *
     */
    public record Embedding(List<Float> values) {
    }
    //The nested Embedding record is implicitly static, so it does not require an instance of the outer record to be constructed.
}