-- V2: category.id and product.id move from numbers (BIGINT AUTO_INCREMENT) to UUIDs.
--
-- Why BINARY(16) and not CHAR(36)?
--   A UUID is exactly 128 bits = 16 bytes. BINARY(16) stores it as those raw bytes, so every
--   row costs 16 bytes per id. CHAR(36) would store the dashed text form ("36 chars"), which is
--   2.25x bigger, and with utf8mb4 the temporary/sort buffers can use up to 4 bytes per char.
--   InnoDB also copies the primary key into every secondary index, so a smaller key keeps all
--   indexes smaller too. BINARY(16) is also a fixed length, so lookups are plain byte compares
--   (no collation, no case folding, no trailing-space rules like CHAR/VARCHAR).
--   MySQL converts between the two forms with UUID_TO_BIN() / BIN_TO_UUID(), so the app still
--   works with normal java.util.UUID values.
--
-- Why not run a single "ALTER TABLE ... MODIFY id BINARY(16)"?
--   There is no implicit BIGINT -> UUID conversion: every row needs a brand new value, and every
--   product.category_id has to be rewritten to the new category id. So we do it in three phases:
--   add new columns -> backfill them (old data still intact) -> drop the old columns and rename.
--   Keeping the old columns around until phase 2 means the data is still readable during the
--   backfill and a mistake is recoverable. Take a backup before running this (see
--   backup-before-uuid.sql in the project root).
--
-- Note: Flyway runs this once and these statements are not idempotent. If the migration fails
-- half way, fix the schema by hand or restore it from the dump and run "flyway repair" before retrying.
--
-- The three steps below follow the usual expand -> migrate -> contract pattern, so the app keeps
-- working while the data is being rewritten:
--   Stage 1 (expand):  add the new BINARY(16) columns next to the old ones.
--   Stage 2 (migrate): fill the new columns and translate the category links.
--   Stage 3 (contract): drop the old columns once nothing reads them any more.
--
-- Careful: in MySQL a comment must be "--" followed by a space. Writing "--stage 1" is not a
-- comment, it is parsed as two minus signs and the migration fails with a syntax error (1064).
-- Step 1: give every old row a new UUID, and point each product to the new id of its category
--
-- The new columns start as nullable so the ALTER succeeds even on tables that already contain
-- rows (adding a NOT NULL column without a default to a non-empty table is rejected in strict mode).
ALTER TABLE category ADD COLUMN new_id BINARY(16);
-- UUID() returns a version 1 (time based) UUID, UUID_TO_BIN() packs it into 16 bytes.
-- The default byte order is used here, so any read must also use plain BIN_TO_UUID(id) without
-- the swap flag. If you ever switch to UUID_TO_BIN(UUID(), 1) for better index locality, every
-- write and read has to use the same flag, otherwise the stored bytes are silently different.
UPDATE category SET new_id = UUID_TO_BIN(UUID());

ALTER TABLE product ADD COLUMN new_id BINARY(16), ADD COLUMN new_category_id BINARY(16);
-- A fresh UUID per product row. UUID() is evaluated per row, not once per statement.
UPDATE product SET new_id = UUID_TO_BIN(UUID());
-- This must run AFTER the category update above, otherwise c.new_id is still NULL and the join
-- would wipe the links. The JOIN only touches rows that actually have a category, so products
-- with category_id = NULL keep new_category_id = NULL (no invented parent).
UPDATE product p JOIN category c ON c.id = p.category_id SET p.new_category_id = c.new_id;

-- Step 2: remove the old number columns, and the link that used them
--
-- The foreign key is dropped BY NAME, and Hibernate picks that name (not us), so it must come
-- before the columns it protects. Hibernate's names look random but are not: it hashes the table,
-- the columns and the naming strategy, so the same entity mapping produces the same name on every
-- machine as long as the mapping, naming strategy and Hibernate version are unchanged. That is why
-- FK1mtsbur82frn64de7balymq9s can be written out literally here. It is still a hardcoded name, so
-- check it first with  SHOW CREATE TABLE product or in V1__baseline.sql;  after any mapping change or if the constraint was
-- created by another tool. MySQL refuses to drop a column that a foreign key still uses
-- (error 1828), so this ordering is required, not stylistic.
ALTER TABLE product DROP FOREIGN KEY FK1mtsbur82frn64de7balymq9s;

-- MySQL requires an AUTO_INCREMENT column to be part of a key, and it must be the first column of
-- an index (error 1075: "there can be only one auto column and it must be defined as a key").
-- Leaving AUTO_INCREMENT on id while the primary key is being dropped or the column is being
-- removed makes the next statement fail, and a MySQL ALTER TABLE is atomic - the whole statement
-- rolls back, so this cannot be "fixed" by a later one. Removing AUTO_INCREMENT first makes the
-- column an ordinary BIGINT, which can then be dropped safely. From here on the database no
-- longer invents ids: the application must always supply the UUID.
ALTER TABLE product MODIFY id BIGINT NOT NULL;
-- One statement so id and category_id disappear together with the primary key, and MySQL never
-- sees a table whose primary key points at a column that no longer exists. AUTO_INCREMENT is
-- already gone thanks to the MODIFY above, so DROP PRIMARY KEY is allowed here.
ALTER TABLE product DROP PRIMARY KEY, DROP COLUMN id, DROP COLUMN category_id;
-- Same two-step for category: remove AUTO_INCREMENT, then drop key + column in one ALTER, so no
-- intermediate state exists where the auto column has lost its key.
ALTER TABLE category MODIFY id BIGINT NOT NULL;
ALTER TABLE category DROP PRIMARY KEY, DROP COLUMN id;

-- Step 3: the new columns take the old names and become the keys
-- NOT NULL is explicit even though PRIMARY KEY implies it: it documents the intent and keeps the
-- column definition honest if the key is ever reworked. Category goes first because the product
-- foreign key added below needs a unique index on category.id to point at.
ALTER TABLE category CHANGE new_id id BINARY(16) NOT NULL, ADD PRIMARY KEY (id);
-- category_id stays nullable on purpose: the baseline schema allowed a product without a category,
-- and those rows were legitimately left NULL in step 1. Making it NOT NULL here would either fail
-- or force us to delete/guess data.
-- No leftover numeric or CHAR ids exist at this point, so the foreign key is created on matching
-- BINARY(16) columns; the types must be identical or MySQL rejects the constraint.
ALTER TABLE product CHANGE new_id id BINARY(16) NOT NULL, CHANGE new_category_id category_id BINARY(16), ADD PRIMARY KEY (id);
-- Re-added with a readable, stable name of our own instead of Hibernate's hash, and now it can
-- finally be created since category.id is a primary key again. MySQL builds the supporting index
-- for this key automatically; dropping the old KEY index above did not orphan anything.
ALTER TABLE product ADD CONSTRAINT fk_product_category FOREIGN KEY (category_id) REFERENCES category (id);

-- Note: the old numeric ids are gone for good, so anything outside this database that stored them
-- (logs, bookmarks, external APIs, exported files) must be migrated to the new UUIDs separately.
