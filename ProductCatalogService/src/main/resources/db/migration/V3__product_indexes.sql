-- V3: indexes to support product search and price-ordered listing.
--
-- idx_product_search is a FULLTEXT index over (name, description). MySQL can only use it
-- for MATCH(name, description) AGAINST (...), not for LIKE '%term%' queries.
-- idx_product_price_id is a regular B-tree index over (price, id): with V2 product.id is
-- BINARY(16), and MySQL appends the primary key to secondary indexes anyway, so listing by
-- price with id as the tie-breaker can be read straight from this index.
--
-- The FULLTEXT index needs both columns to be CHAR/VARCHAR/TEXT. Here they are
-- varchar(255), which is allowed, and NULLs are simply not indexed by FULLTEXT.

CREATE FULLTEXT INDEX idx_product_search
ON product (name, description);

CREATE INDEX idx_product_price_id
ON product (price, id);
