-- V4: store the product's vector embedding on the product row.
--
-- embedding holds the serialized embedding JSON written by the application (see
-- Product.embedding, mapped as LONGVARCHAR). MEDIUMTEXT gives up to 16 MB of text, which is
-- plenty for a vector serialized as JSON, while staying a TEXT type rather than JSON so the
-- exact serialized form can be kept without MySQL re-formatting it.
--
-- The column is nullable on purpose: existing rows have no embedding yet, and adding a
-- NOT NULL column without a default to a non-empty table fails in strict mode.
-- There is no index on embedding; it is not compared or filtered in SQL.

ALTER TABLE product ADD COLUMN embedding MEDIUMTEXT;
