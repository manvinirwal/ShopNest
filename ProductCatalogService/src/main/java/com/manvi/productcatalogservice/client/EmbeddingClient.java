package com.manvi.productcatalogservice.client;

import com.manvi.productcatalogservice.dto.GeminiEmbeddingResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

/**
 * HTTP client responsible for communicating with the Gemini Embedding API.
 *
 * Responsibilities:
 * 1. Generate embeddings for product documents and customer search queries.
 * 2. Convert API response vectors into primitive float arrays.
 * 3. Serialize embeddings into text for database storage.
 * 4. Deserialize stored embeddings for similarity calculations.
 *
 * This client handles external API communication and vector conversion.
 * Product persistence, similarity calculation and search ranking
 * are handled separately by the service layer
 * specifically Product perisitence by ProductEmbedder one time job runner.
 */
@Component
public class EmbeddingClient {

    // Embedding model used to convert text into numerical vectors.
    // Product and query embeddings must use the same model and
    // dimensionality to ensure meaningful similarity comparison.
    private static final String MODEL = "gemini-embedding-001";

    // Number of numerical dimensions in each generated embedding.
    // Smaller vectors reduce storage and similarity computation costs,
    // but may affect retrieval quality.
    private static final int DIMENSIONS = 768;

    // Synchronous HTTP client used to communicate with Gemini.
    // Configured once and reused across embedding requests.
    private final RestClient restClient;

    public EmbeddingClient(
            RestClient.Builder builder,
            @Value("${embedding.url:https://generativelanguage.googleapis.com/v1beta}")
            String url,
            @Value("${embedding.api-key}") String apiKey) {

        // Configure the HTTP client with:
        // 1. Base URL: common prefix for all Gemini API endpoints.
        // 2. API key: authentication header included in every request.
        //
        // The API key is injected from external configuration
        // rather than being hardcoded in the source code.
        this.restClient = builder
                .baseUrl(url)
                .defaultHeader("x-goog-api-key", apiKey)
                .build();
    }

    /**
     * Generates embeddings for multiple input texts using a single
     * batch API request.
     *
     * Batch processing reduces HTTP round trips and network overhead
     * compared to making a separate API request for each input text.
     *
     * Each input text produces its own independent embedding vector.
     * The texts are not combined into a single embedding.
     *
     * Supported retrieval task types:
     *
     * RETRIEVAL_DOCUMENT:
     * Used for product names and descriptions that will be stored
     * and searched later.
     *
     * RETRIEVAL_QUERY:
     * Used for customer search queries at search time.
     *
     * These task types optimize the embeddings for matching
     * search queries against relevant documents.
     *
     * @param texts input texts to convert into embeddings
     * @param kind  embedding task type
     * @return one float array per input text, in the original input order
     */
    public List<float[]> embed(List<String> texts, String kind) {

        // Convert each input text into an individual embedding request.
        //
        // Map<String, Object> is used because the request contains
        // heterogeneous values: strings, nested maps, lists and integers.
        //
        // Map.of() and List.of() create unmodifiable collections,
        // which are sufficient because the request is not modified
        // after construction.
        List<Map<String, Object>> requests = texts.stream()
                .map(text -> Map.<String, Object>of(

                        // Fully qualified model name required
                        // in the Gemini request body.
                        "model", "models/" + MODEL,

                        // Gemini represents input content as a
                        // collection of parts. Each part can carry
                        // content such as text.
                        "content", Map.of(
                                "parts", List.of(
                                        Map.of("text", text))),

                        // Tell the model whether the input represents
                        // a searchable document or a search query.
                        "taskType", kind,

                        // Request a fixed-dimensional embedding.
                        // Every product and query vector must have
                        // the same number of dimensions.
                        "outputDimensionality", DIMENSIONS

                )).toList();

        // Send a single HTTP POST request containing all the
        // individual embedding requests.
        GeminiEmbeddingResponse response = restClient.post()

                // Append the endpoint to the configured base URL.
                // RestClient substitutes {model} with MODEL.
                //
                // Final URL:
                // https://generativelanguage.googleapis.com/v1beta
                // /models/gemini-embedding-001:batchEmbedContents
                .uri("/models/{model}:batchEmbedContents", MODEL)

                // Wrap the individual requests inside the top-level
                // "requests" array expected by the batch API.
                //
                // Spring's HTTP message converter uses Jackson
                // to serialize the Java Map into a JSON request body.
                .body(Map.of("requests", requests))

                // Prepare the response for extraction.
                // By default, RestClient throws an exception
                // for HTTP 4xx and 5xx responses.
                .retrieve()

                // Execute the HTTP request and deserialize the JSON
                // response into the GeminiEmbeddingResponse record.
                //
                // Jackson uses the record's canonical constructor
                // to initialize its components.
                .body(GeminiEmbeddingResponse.class);

        // Extract the embedding vectors from the response.
        //
        // response.embeddings() returns List<Embedding>.
        // e.values() returns List<Float> for an individual embedding.
        //
        // Convert each List<Float> into a primitive float[] to avoid
        // boxing overhead during numerical operations such as
        // dot product and cosine similarity.
        //
        // The response embeddings correspond to the input texts
        // in their original request order.
        return response.embeddings().stream()
                .map(e -> toNumbers(e.values()))
                .toList();
    }

    /**
     * Serializes a numerical embedding vector into comma-separated
     * text for database storage.
     *
     * Example:
     * Input:  float[] {0.12f, -0.03f, 0.51f}
     * Output: "0.12,-0.03,0.51"
     *
     * The serialized string can be stored in the MEDIUMTEXT
     * embedding column of the product table.
     *
     * This method performs serialization, not embedding generation.
     * It changes only the representation of the existing vector.
     *
     * @param numbers numerical embedding vector
     * @return comma-separated representation of the vector
     */
    public static String toText(float[] numbers) {

        // StringBuilder avoids repeatedly creating intermediate
        // String objects during string concatenation.
        StringBuilder text = new StringBuilder();

        for (float number : numbers) {

            // Append a comma before every value except the first.
            // This prevents leading and trailing delimiters.
            //
            // append(float) converts the numerical value into
            // its string representation automatically.
            text.append(text.isEmpty() ? "" : ",")
                    .append(number);
        }

        // Convert the mutable StringBuilder into an immutable String.
        return text.toString();
    }

    /**
     * Deserializes an embedding retrieved from the database
     * into a primitive numerical array.
     *
     * Example:
     * Input:  "0.12,-0.03,0.51"
     * Output: float[] {0.12f, -0.03f, 0.51f}
     *
     * MySQL stores the embedding as ordinary text. It must be
     * reconstructed into a numerical vector before performing
     * similarity calculations in Java.
     *
     * Assumes the input is a valid, non-empty serialized embedding.
     *
     * @param text comma-separated embedding retrieved from the database
     * @return reconstructed numerical embedding vector
     */
    public static float[] toNumbers(String text) {

        // Split the serialized string into individual numerical
        // strings using the comma delimiter.
        String[] parts = text.split(",");

        // Allocate a primitive array with one element
        // for each dimension of the embedding.
        float[] numbers = new float[parts.length];

        for (int i = 0; i < numbers.length; i++) {

            // Parse each numerical string into a primitive float.
            // Invalid numerical values cause NumberFormatException.
            numbers[i] = Float.parseFloat(parts[i]);
        }

        return numbers;
    }

    /**
     * Converts the Gemini API response from List<Float>
     * into a primitive float array.
     *
     * Unlike toNumbers(String), this method does not perform
     * text parsing because the input values are already numerical.
     *
     * This is an overloaded version of toNumbers(), intended
     * specifically for processing the embedding API response.
     *
     * Kept private because this conversion is an internal
     * implementation detail of the HTTP client.
     *
     * @param values numerical values returned by Gemini
     * @return primitive numerical embedding vector
     */
    private static float[] toNumbers(List<Float> values) {

        // Allocate an array matching the dimensionality
        // of the embedding returned by Gemini.
        float[] numbers = new float[values.size()];

        for (int i = 0; i < numbers.length; i++) {

            // Java automatically unboxes the Float wrapper
            // object into a primitive float.
            numbers[i] = values.get(i);
        }

        return numbers;
    }
}