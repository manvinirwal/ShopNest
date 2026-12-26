package com.manvi.productcatalogservice.service;

import com.manvi.productcatalogservice.client.EmbeddingClient;
import com.manvi.productcatalogservice.dto.MeaningHitDto;
import com.manvi.productcatalogservice.dto.SearchRequestDto;
import com.manvi.productcatalogservice.model.enums.State;
import com.manvi.productcatalogservice.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;

import java.util.Comparator;
import java.util.List;

/**
 * Provides semantic search functionality for the product catalog.
 *
 * Unlike traditional keyword search, which matches words or characters,
 * semantic search attempts to retrieve products based on the meaning
 * and context of the customer's search query.
 *
 * Search process:
 * 1. Generate an embedding for the customer's search query.
 * 2. Retrieve active products with precomputed embeddings.
 * 3. Calculate cosine similarity between the query embedding
 *    and each product embedding.
 * 4. Rank products in descending order of similarity.
 * 5. Return the top K most relevant products.
 *
 * If the external embedding API fails, fall back to traditional
 * keyword-based search to maintain search availability.
 */
@Service
@RequiredArgsConstructor
public class MeaningSearchService {

    private static final Logger log =
            LoggerFactory.getLogger(MeaningSearchService.class);

    // Repository used to retrieve products and their
    // precomputed embeddings from the database.
    private final ProductRepository productRepo;

    // HTTP client used to generate an embedding for the
    // customer's search query through the Gemini Embedding API.
    private final EmbeddingClient embeddingClient;

    // Traditional keyword-based search service.
    // Used as a fallback when semantic search cannot communicate
    // successfully with the external embedding API.
    private final SearchService searchService;

    /**
     * Performs semantic search using exhaustive vector similarity.
     *
     * Product embeddings are generated beforehand by ProductEmbedder
     * and stored in the database. Therefore, only the customer's
     * query needs to be embedded at search time.
     *
     * This implementation performs brute-force similarity search,
     * meaning every eligible product embedding is compared against
     * the query embedding.
     *
     * Time complexity:
     * - Similarity calculations: O(N * d)
     * - Sorting products by similarity: O(N log N)
     * - Overall: O(N * d + N log N)
     *
     * Where N is the number of eligible products and
     * d is the dimensionality of each embedding.
     *
     * These complexities exclude database access, text deserialization
     * and external API latency.
     *
     * @param text customer's natural-language search query
     * @param k maximum number of products to return
     * @return products ranked by descending semantic similarity,
     *         or keyword search results if the embedding API fails
     */
    public List<MeaningHitDto> search(String text, int k) {

        try {

            // Generate an embedding for the customer's search query.
            //
            // The embedding client supports batch requests, so the
            // single search query is wrapped inside List.of().
            //
            // RETRIEVAL_QUERY tells the embedding model that this
            // text will be used to retrieve relevant documents.
            //
            // Product embeddings were generated using
            // RETRIEVAL_DOCUMENT.
            //
            // Since only one input text is supplied, the response
            // is expected to contain exactly one embedding vector.
            // get(0) extracts that vector from List<float[]>.
            float[] query = embeddingClient
                    .embed(List.of(text), "RETRIEVAL_QUERY")
                    .get(0);

            // Retrieve all active products from the database.
            //
            // Note: findAllByState() loads the complete result into
            // memory before stream processing begins.
            return productRepo.findAllByState(State.ACTIVE)
                    .stream()

                    // Exclude products whose embeddings have not
                    // yet been generated or stored in the database.
                    //
                    // This prevents attempting to deserialize
                    // a null embedding.
                    .filter(product -> product.getEmbedding() != null)

                    // Transform each eligible Product into a
                    // MeaningHitDto containing:
                    // 1. Product name
                    // 2. Cosine similarity score
                    //
                    // Product embeddings are stored as comma-separated
                    // strings in MySQL's MEDIUMTEXT column.
                    //
                    // toNumbers() reconstructs the stored embedding
                    // into a primitive float[] before comparison.
                    //
                    // Higher cosine similarity generally indicates
                    // greater semantic relevance to the search query.
                    .map(product -> new MeaningHitDto(
                            product.getName(),
                            cosine(
                                    query,
                                    EmbeddingClient.toNumbers(
                                            product.getEmbedding()
                                    )
                            )
                    ))

                    // Sort products by cosine similarity in
                    // descending order, placing the most relevant
                    // products first.
                    //
                    // comparingDouble() compares primitive double
                    // scores without unnecessary boxing.
                    //
                    // reversed() changes the default ascending
                    // ordering into descending ordering.
                    //
                    // Sorting all eligible products requires
                    // O(N log N) time in the worst case.
                    .sorted(
                            Comparator.comparingDouble(
                                    MeaningHitDto::score
                            ).reversed()
                    )

                    // Return at most K products with the highest
                    // cosine similarity scores.
                    //
                    // If fewer than K eligible products exist,
                    // all available results are returned.
                    //
                    // Important: limit(k) does not avoid calculating
                    // similarity or sorting all eligible products,
                    // because it is applied after sorted().
                    .limit(k)

                    // Terminal stream operation that triggers
                    // execution of the preceding stream pipeline
                    // and collects the results into an
                    // unmodifiable List.
                    .toList();

        } catch (RestClientException e) {

            // Graceful degradation:
            //
            // Semantic search depends on an external embedding API.
            // If that API fails due to connectivity problems,
            // configured request timeouts, HTTP errors or other
            // RestClient failures, use traditional keyword search.
            //
            // This prevents an external dependency failure from
            // making the entire product search feature unavailable.
            log.warn(
                    "Meaning search failed ({}). Using the plain search.",
                    e.getMessage()
            );

            // Construct a request for the existing keyword-based
            // search service using the original customer query.
            SearchRequestDto request = new SearchRequestDto();

            request.setQuery(text);

            // Request up to K results from traditional search.
            // The actual page size remains subject to the
            // SearchService's pagination rules.
            request.setSize(k);

            // Reuse the existing SearchService rather than
            // duplicating keyword search logic.
            //
            // SearchService returns Page<Product>.
            //
            // Page.map() converts each Product into MeaningHitDto
            // while preserving pagination metadata.
            //
            // The similarity score is null because keyword search
            // does not calculate cosine similarity.
            //
            // A null score indicates that semantic similarity
            // was not calculated, rather than indicating zero
            // semantic similarity.
            //
            // getContent() extracts the result list from the Page.
            return searchService.search(request)
                    .map(product -> new MeaningHitDto(
                            product.getName(),
                            null
                    ))
                    .getContent();
        }
    }

    /**
     * Calculates cosine similarity between two numerical vectors.
     *
     * Cosine similarity measures the angle between two vectors
     * rather than the difference between their magnitudes.
     *
     * Formula:
     *
     *                    A · B
     * cosine(A, B) = ----------------
     *                 ||A|| * ||B||
     *
     * Where:
     * A · B = dot product of vectors A and B
     * ||A|| = Euclidean magnitude of vector A
     * ||B|| = Euclidean magnitude of vector B
     *
     * The mathematical result lies between -1 and 1:
     *
     *  1  -> vectors point in the same direction
     *  0  -> vectors are orthogonal
     * -1  -> vectors point in opposite directions
     *
     * For semantic search, higher scores generally indicate
     * more relevant products.
     *
     * Assumptions:
     * - Both vectors have the same dimensionality.
     * - Neither vector has zero magnitude.
     * - Both vectors contain valid, finite numerical values.
     *
     * Time complexity: O(d)
     * Auxiliary space complexity: O(1)
     *
     * @param a query embedding
     * @param b product embedding
     * @return cosine similarity score between the two vectors
     */
    static double cosine(float[] a, float[] b) {

        // Accumulate the dot product and squared magnitudes
        // of both vectors in a single traversal.
        //
        // double accumulators provide greater precision
        // when summing floating-point values.
        double dot = 0;
        double lengthA = 0;
        double lengthB = 0;

        for (int i = 0; i < a.length; i++) {

            // Dot product:
            // Sum of products of corresponding vector components.
            //
            // A · B = a1*b1 + a2*b2 + ... + ad*bd
            dot += a[i] * b[i];

            // Sum of squared components of vector A.
            //
            // ||A||² = a1² + a2² + ... + ad²
            lengthA += a[i] * a[i];

            // Sum of squared components of vector B.
            //
            // ||B||² = b1² + b2² + ... + bd²
            lengthB += b[i] * b[i];
        }

        // Take the square root of each sum of squares
        // to obtain the Euclidean magnitude of each vector.
        //
        // Divide the dot product by the product of magnitudes
        // to calculate cosine similarity.
        //
        // Normalizing by vector magnitudes makes the similarity
        // dependent on direction rather than vector length.
        return dot /
                (Math.sqrt(lengthA) * Math.sqrt(lengthB));
    }
}