package com.manvi.productcatalogservice.service;

import com.manvi.productcatalogservice.client.EmbeddingClient;
import com.manvi.productcatalogservice.model.Product;
import com.manvi.productcatalogservice.model.enums.State;
import com.manvi.productcatalogservice.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;

import java.util.List;

/**
 * Responsible for generating and storing embeddings for existing
 * active products at application startup.
 *
 * This process is also known as embedding backfilling.
 *
 * Product embeddings are precomputed and persisted in the database
 * so that they do not need to be regenerated for every customer
 * search request.
 *
 * During semantic search, only the customer's query needs to be
 * embedded and compared against the stored product embeddings.
 *
 * This component is enabled only when the configuration property
 * search.embed-on-start is explicitly set to true.
 */
@Component
@ConditionalOnProperty(
        name = "search.embed-on-start",
        havingValue = "true"
)
@RequiredArgsConstructor
public class ProductEmbedder implements ApplicationRunner {

    private static final Logger log =
            LoggerFactory.getLogger(ProductEmbedder.class);

    // Repository used to retrieve active products and persist
    // their generated embeddings in the database.
    private final ProductRepository productRepo;

    // HTTP client responsible for generating embeddings through
    // the external Gemini Embedding API.
    private final EmbeddingClient embeddingClient;

    // Waiting period before retrying a request rejected due to
    // rate limiting (HTTP 429 Too Many Requests).
    //
    // An additional two seconds are included beyond one minute
    // to allow the rate-limit window to potentially reset.
    long waitSeconds = 62;

    /**
     * ApplicationRunner is a Spring Boot interface whose run()
     * method is automatically invoked during application startup,
     * after the ApplicationContext has been initialized and before
     * the application is considered ready to serve traffic.
     *
     * This method executes once per application startup, provided
     * that search.embed-on-start=true.
     *
     * It retrieves active products, generates their embeddings
     * in batches and persists the serialized vectors.
     *
     * @param args command-line arguments passed to the application
     */
    @Override
    public void run(ApplicationArguments args) {

        // Retrieve all active products from the database.
        //
        // Inactive or deleted products are excluded because
        // they should not participate in product search.
        //
        // Note: This loads all active products into memory,
        // including products that already have embeddings.
        List<Product> products =
                productRepo.findAllByState(State.ACTIVE);

        // Process products in batches of at most 100.
        //
        // Batch processing reduces HTTP round trips compared
        // to generating an embedding for each product separately.
        //
        // The batch size must respect the embedding provider's
        // request-size and rate-limit constraints.
        for (int from = 0; from < products.size(); from += 100) {

            // subList() uses an inclusive starting index and
            // an exclusive ending index.
            //
            // Math.min() ensures that the final batch does not
            // exceed the total number of available products.
            //
            // Example: 250 products produce batches of
            // 100, 100 and 50 products.
            List<Product> batch = products.subList(
                    from,
                    Math.min(from + 100, products.size())
            );

            // Convert each product into a meaningful textual
            // representation using its name, description and category.
            //
            // Generate embeddings for all texts in the batch
            // using a single HTTP request.
            //
            // embedWithRetry() handles HTTP 429 responses by
            // waiting before attempting the request again.
            //
            // The returned embeddings follow the same order
            // as the input product texts.
            List<float[]> numbers = embedWithRetry(
                    batch.stream()
                            .map(this::textOf)
                            .toList()
            );

            // Associate each generated embedding with its
            // corresponding product using the batch index.
            for (int i = 0; i < batch.size(); i++) {

                // Convert the numerical vector into comma-separated
                // text because the product's embedding column
                // is stored as MEDIUMTEXT in MySQL.
                //
                // Example:
                // float[] {0.12f, -0.03f, 0.51f}
                // becomes "0.12,-0.03,0.51".
                batch.get(i).setEmbedding(
                        EmbeddingClient.toText(numbers.get(i))
                );

                // Persist the updated product embedding.
                //
                // Since the product already exists in the database,
                // save() updates its persistent state.
                //
                // Products are currently saved individually.
                productRepo.save(batch.get(i));
            }
        }

        // Log the total number of products processed after
        // all batches have been successfully completed.
        log.info("Made the numbers for {} products", products.size());
    }

    /**
     * Generates embeddings with a limited retry mechanism
     * for HTTP 429 Too Many Requests responses.
     *
     * Embedding providers impose rate limits to restrict the
     * number of requests, input texts or tokens processed
     * within a particular time period.
     *
     * If the provider rejects a request due to rate limiting,
     * wait for a fixed duration before retrying the same batch.
     *
     * Retry policy:
     * - Maximum total attempts: 3
     * - Maximum retries: 2
     * - Waiting duration between attempts: 62 seconds
     *
     * Only HTTP 429 errors are retried by this implementation.
     * Other HTTP errors and network failures propagate immediately.
     *
     * @param texts product texts to convert into embeddings
     * @return generated embedding vectors
     */
    private List<float[]> embedWithRetry(List<String> texts) {

        // No explicit termination condition is required because
        // the method either returns successfully or throws an exception.
        for (int attempt = 1; ; attempt++) {

            try {

                // RETRIEVAL_DOCUMENT tells Gemini that these texts
                // represent documents that will be stored and
                // retrieved later through semantic search.
                //
                // Customer search queries use RETRIEVAL_QUERY instead.
                //
                // If the request succeeds, return immediately
                // without performing any further retries.
                return embeddingClient.embed(
                        texts,
                        "RETRIEVAL_DOCUMENT"
                );

            } catch (HttpClientErrorException.TooManyRequests e) {

                // HTTP 429 indicates that the embedding provider
                // has rejected the request due to rate limiting.
                //
                // RestClient converts the HTTP 429 response into
                // HttpClientErrorException.TooManyRequests.

                // Stop retrying after the third failed attempt.
                // Propagate the original HTTP exception to the caller.
                if (attempt == 3) {
                    throw e;
                }

                log.info(
                        "Too many requests. Waiting {} seconds, then trying again.",
                        waitSeconds
                );

                try {

                    // Pause the current thread before retrying.
                    //
                    // Thread.sleep() accepts milliseconds,
                    // so convert seconds into milliseconds.
                    //
                    // This is a fixed-delay retry strategy,
                    // not an exponential backoff strategy.
                    Thread.sleep(waitSeconds * 1000);

                } catch (InterruptedException interrupted) {

                    // Thread.sleep() throws InterruptedException
                    // if another thread interrupts the sleeping thread.
                    //
                    // Throwing InterruptedException clears the
                    // thread's interrupted status.
                    //
                    // Restore the interrupted status so that
                    // higher-level code can detect the interruption
                    // and respond appropriately.
                    Thread.currentThread().interrupt();

                    // Abort the retry process and propagate the
                    // original HTTP 429 exception.
                    throw e;
                }
            }
        }
    }

    /**
     * Constructs the textual representation of a product
     * that will be passed to the embedding model.
     *
     * Combining the product name, description and category
     * provides richer semantic context than embedding
     * the product name alone.
     *
     * Example:
     * "Hydrating Face Cream. Moisturizer for dry skin.
     *  Category: Skincare"
     *
     * The embedding model converts this combined text
     * into a single numerical vector for the product.
     *
     * @param product product whose embedding will be generated
     * @return combined product text
     */
    private String textOf(Product product) {

        // Include category information only if the product
        // has an associated category.
        //
        // The null check prevents a NullPointerException
        // when accessing the category name.
        String category = product.getCategory() == null
                ? ""
                : " Category: " + product.getCategory().getName();

        // Combine searchable product attributes into one text.
        // Each product generates one embedding vector.
        return product.getName()
                + ". "
                + product.getDescription()
                + category;
    }
}