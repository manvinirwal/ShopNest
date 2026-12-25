package com.manvi.productcatalogservice.service;

import com.manvi.productcatalogservice.dto.SearchRequestDto;
import com.manvi.productcatalogservice.model.Product;
import com.manvi.productcatalogservice.model.enums.State;
import com.manvi.productcatalogservice.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

import java.util.Set;

@Service
@RequiredArgsConstructor
public class SearchService {

    private final ProductRepository productRepo;


    private static final Set<String> SORTABLE = Set.of("name", "price");
    private static final int MAX_SIZE = 50;

    private Pageable pageable(SearchRequestDto request) {
        String sortBy = request.getSortBy() == null ? "name" : request.getSortBy();
        if (!SORTABLE.contains(sortBy)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "You can sort by name or price, not by '" + sortBy + "'.");
        }
        int page = request.getPage() == null ? 0 : Math.max(request.getPage(), 0);
        int size = request.getSize() == null ? 20 : Math.min(Math.max(request.getSize(), 1), MAX_SIZE);
        //return PageRequest.of(page, size, Sort.by(sortBy));
        // Sort by the requested field first and use the unique product ID
        // as a tie-breaker when multiple products have the same sort value.
        //
        // Without a unique tie-breaker, the database may return tied rows
        // in a different order across page requests, causing duplicate
        // or missing products during pagination.
        //
        // Adding ID as the final sort field ensures deterministic ordering
        // as long as the underlying data remains unchanged.

        return PageRequest.of(page, size, Sort.by(sortBy).and(Sort.by("id")));

    }

    /**
     * Escapes LIKE wildcard characters in customer input
     * so they are treated as literal characters.
     *
     * Parameter binding prevents SQL injection but does not
     * prevent LIKE from interpreting '%' and '_' as wildcards.
     *
     * The escape character '!' must match the ESCAPE clause
     * defined in the repository query.
     */
    private String escapeLike(String word) {
        return word
                // Escape the escape character itself first.The escape character itself must be escaped before escaping the wildcard characters.
                // because the subsequent replacements introduce new ! characters that must not be escaped again.
                .replace("!", "!!")

                // Treat '%' literally instead of matching
                // zero or more characters.
                .replace("%", "!%")

                // Treat '_' literally instead of matching
                // exactly one character.
                .replace("_", "!_");
    }

    public Page<Product> search(SearchRequestDto request) {

        String word = request.getQuery();

        // Null, empty or whitespace-only input disables
        // text filtering through the repository's :word is null
        // condition.
        String pattern = null;

        if (StringUtils.hasText(word)) {

            // Escape only customer-supplied characters first.
            // Then add intentional '%' wildcards at both ends
            // to perform a substring search.
            pattern = "%" + escapeLike(word.trim()) + "%";
        }

        return productRepo.search(
                State.ACTIVE,
                pattern,
                request.getMaxPrice(),
                //PageRequest.of(0, 20)
                pageable(request)
        );
    }
}