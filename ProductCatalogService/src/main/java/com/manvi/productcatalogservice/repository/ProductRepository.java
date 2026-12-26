package com.manvi.productcatalogservice.repository;

import com.manvi.productcatalogservice.model.Product;
import com.manvi.productcatalogservice.model.enums.State;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public  interface ProductRepository extends JpaRepository<Product, UUID> {


    Optional<Product> findByIdAndState(UUID id, State state);



  // solves N+1 query problem in hibernate-- tells to fetch eagerly instead of fetching category in another N queries
    // this is better than  FetchType.EAGER at enitiy level
  // Using FetchType.EAGER makes the category relationship permanently eager across your entire application, whereas @EntityGraph is a temporary override for specific queries.
    // if multilple fetching-@EntityGraph(attributePaths = {"category", "supplier", "manufacturer"})
    @EntityGraph(attributePaths = {"category"})
    Page<Product> findByPriceBetweenAndState(BigDecimal min, BigDecimal max, State state, Pageable pageable);



    // @EntityGraph(attributePaths = {"category"})
    //    List<Product> findAll();

    // other option is using jpql to tell fetch eagerly
    @Query("SELECT p from Product p LEFT JOIN FETCH p.category c")
    List<Product> findAllProducts();


  Page<Product> findAllByState(State state, Pageable pageable);

  List<Product> findAllByState(State state);






  /*
   * :pattern is a bound parameter, not executable SQL.
   * Parameter binding prevents SQL injection.
   *
   * ESCAPE '!' tells the database to interpret:
   * !% as a literal percentage sign
   * !_ as a literal underscore
   * !! as a literal exclamation mark
   *
   * Parameter binding and wildcard escaping solve different problems:
   * - Parameter binding prevents modification of SQL structure.
   * - Wildcard escaping prevents unintended LIKE pattern matching.
   *
   * LOWER() makes the search case-insensitive.
   * for derived query methods using keywords such as Containing, StartingWith and EndingWith,
   *  Spring Data JPA automatically escapes standard LIKE wildcard characters in the supplied arguments.
   * Page<Product> findByNameContainingIgnoreCase(
        String keyword,
        Pageable pageable);
   */
  @EntityGraph(attributePaths = "category")
  @Query("select p from Product p where p.state = :state "
          + "and (:word is null "
          + "or p.name like :word escape '!' "
          + "or p.description like :word escape '!') "
          + "and (:maxPrice is null or p.price <= :maxPrice)")
  Page<Product> search(State state, String word,
                       BigDecimal maxPrice, Pageable pageable);


  //

}
