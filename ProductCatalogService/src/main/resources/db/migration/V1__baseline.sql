-- V1: baseline schema for productcatalogservice.
--
-- Where this file came from
--   The database already existed before Flyway was added to the project. It was created by
--   Hibernate's ddl-auto while the entities were being built, so there was never a migration that
--   "created" it. To bring Flyway in without touching the live data, the schema was captured with
--   mysqldump 8.0.46 into backup-before-uuid.sql (host localhost, database productcatalogservice)
--   and this V1 is a trimmed copy of that dump:
--     - kept: the two CREATE TABLE statements, exactly as MySQL printed them
--     - dropped: DROP TABLE IF EXISTS, the INSERT data, LOCK/UNLOCK TABLES and the trailing
--       session-restore lines from the dump
--   So V1 is the recorded starting point of the schema, not hand-written DDL. Do not tidy it up,
--   reorder columns or rename the generated keys: it is supposed to match the dump byte for byte.
--
-- Why an existing database can still be migrated
--   Because the tables are already there, Flyway must not try to create them again. The project
--   configures this in application.properties:
--       spring.flyway.baseline-on-migrate=true
--       spring.flyway.baseline-version=1
--   On a database that already has tables but no flyway_schema_history table, Flyway creates the
--   history table, records version 1 as the baseline and then runs only V2 and later. V1 is
--   therefore documented here but is skipped on those machines - it is history, not something that
--   will execute against production. On a fresh, empty database Flyway does the opposite: no
--   baseline is needed and every migration runs from V1, which is how the schema gets built on a
--   new machine or in a test database.
--
-- Things to know before editing
--   - Once V1 has been applied anywhere, changing this file changes its checksum and Flyway will
--     refuse to start ("Migration checksum mismatch"). Fix a mistake with a new migration instead,
--     or run "flyway repair" if the file is still only local.
--   - The names UK46ccwnsi9409t36lurvtyljak, FK1mtsbur82frn64de7balymq9s and idx_product_name are
--     what Hibernate generated, and the dump preserved them. V2 depends on
--     FK1mtsbur82frn64de7balymq9s by name when it drops the old foreign key, so these names must
--     stay as they are.
--   - AUTO_INCREMENT=25 / AUTO_INCREMENT=195 are the counters left over from the old dev data.
--     They are harmless on a create; the ids themselves are not recreated here because the dump's
--     INSERT statements were intentionally left out. Seed data, if needed, belongs in its own
--     migration.
--   - The /*!40101 SET ... */ lines are MySQL versioned comments carried over from the dump: MySQL
--     executes what is inside them, other tools ignore them. They only pin the client character set
--     for the session while the table is created.
--
-- Note: V2 converts both ids from BIGINT to UUID (BINARY(16)); see V2__ids_to_uuid.sql for why.

/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `category` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `created_at` datetime(6) DEFAULT NULL,
  `last_updated_at` datetime(6) DEFAULT NULL,
  `state` enum('ACTIVE','INACTIVE') DEFAULT NULL,
  `description` varchar(255) DEFAULT NULL,
  `name` varchar(255) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK46ccwnsi9409t36lurvtyljak` (`name`)
) ENGINE=InnoDB AUTO_INCREMENT=25 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `product` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `created_at` datetime(6) DEFAULT NULL,
  `last_updated_at` datetime(6) DEFAULT NULL,
  `state` enum('ACTIVE','INACTIVE') DEFAULT NULL,
  `description` varchar(255) DEFAULT NULL,
  `image_url` varchar(255) DEFAULT NULL,
  `name` varchar(255) DEFAULT NULL,
  `price` decimal(19,3) DEFAULT NULL,
  `category_id` bigint DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `FK1mtsbur82frn64de7balymq9s` (`category_id`),
  KEY `idx_product_name` (`name`),
  CONSTRAINT `FK1mtsbur82frn64de7balymq9s` FOREIGN KEY (`category_id`) REFERENCES `category` (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=195 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
