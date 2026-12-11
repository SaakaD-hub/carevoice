package com.carevoice.staff.adapter.out.persistence;

import com.carevoice.staff.domain.repository.CareEndedClients;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

/**
 * PostgreSQL implementation of {@link CareEndedClients} on {@code staff.care_ended_client}.
 * The per-client lock is a transaction-scoped advisory lock: it is released automatically on
 * commit or rollback, needs no lock table, and two different clients never wait for each other
 * (except on a rare 64-bit hash collision, which only adds a short wait).
 */
@Repository
class JdbcCareEndedClients implements CareEndedClients {

    private static final String LOCK_NAMESPACE = "staff.client-assignment:";

    private final JdbcClient jdbc;

    JdbcCareEndedClients(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void lockClient(UUID clientId) {
        jdbc.sql("SELECT pg_advisory_xact_lock(hashtextextended(:key, 0))")
                .param("key", LOCK_NAMESPACE + clientId)
                .query((rs, n) -> 1)
                .list();
    }

    @Override
    public boolean isCareEnded(UUID clientId) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM staff.care_ended_client WHERE client_id = :id)")
                .param("id", clientId)
                .query(Boolean.class)
                .single();
    }

    @Override
    public void recordCareEnded(UUID clientId, Instant endedAt) {
        jdbc.sql("""
                        INSERT INTO staff.care_ended_client (client_id, ended_at) VALUES (:id, :endedAt)
                        ON CONFLICT (client_id) DO NOTHING
                        """)
                .param("id", clientId)
                .param("endedAt", Timestamp.from(endedAt))
                .update();
    }
}
