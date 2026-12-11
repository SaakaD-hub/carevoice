-- V2: Spring Modulith event publication registry.
-- Owner: shared (infrastructure), used by Spring Modulith 1.4.14 (spring-modulith-events-jdbc).
-- Purely additive: creates one new table in the default schema; V1 tables are not touched.
--
-- Copied from schema-postgresql.sql inside spring-modulith-events-jdbc-1.4.14.jar.
-- Flyway owns this table: spring.modulith.events.jdbc.schema-initialization.enabled=false.
-- One row per (event, listener). completion_date stays NULL until the listener succeeds;
-- incomplete rows are republished on restart (at-least-once delivery).
-- The archive table (schema-postgresql-archive.sql) is not created because the default
-- completion mode (UPDATE) is used.

CREATE TABLE IF NOT EXISTS event_publication
(
  id               UUID NOT NULL,
  listener_id      TEXT NOT NULL,
  event_type       TEXT NOT NULL,
  serialized_event TEXT NOT NULL,
  publication_date TIMESTAMP WITH TIME ZONE NOT NULL,
  completion_date  TIMESTAMP WITH TIME ZONE,
  PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS event_publication_serialized_event_hash_idx ON event_publication USING hash(serialized_event);
CREATE INDEX IF NOT EXISTS event_publication_by_completion_date_idx ON event_publication (completion_date);
