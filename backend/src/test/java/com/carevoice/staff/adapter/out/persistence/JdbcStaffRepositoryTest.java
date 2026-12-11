package com.carevoice.staff.adapter.out.persistence;

import com.carevoice.shared.application.exception.ConcurrentUpdateException;
import com.carevoice.shared.domain.valueobject.LanguageCode;
import com.carevoice.staff.domain.model.Aide;
import com.carevoice.staff.domain.model.Nurse;
import com.carevoice.staff.domain.valueobject.AssignableClient;
import com.carevoice.support.PostgresTestcontainers;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.jdbc.JdbcTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Real PostgreSQL 16 (Testcontainers) with Flyway V1 to V4 applied. Synthetic data. */
@JdbcTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({PostgresTestcontainers.class, JdbcStaffRepository.class, JdbcCareEndedClients.class})
class JdbcStaffRepositoryTest {

    @Autowired
    private JdbcStaffRepository repository;

    @Autowired
    private JdbcCareEndedClients careEnded;

    @Test
    @DisplayName("recording a care-ended client is idempotent and the per-client lock works inside a transaction")
    void careEndedRecord() {
        UUID client = UUID.randomUUID();
        careEnded.lockClient(client);
        assertThat(careEnded.isCareEnded(client)).isFalse();
        careEnded.recordCareEnded(client, java.time.Instant.parse("2026-11-10T14:00:00Z"));
        careEnded.recordCareEnded(client, java.time.Instant.parse("2026-11-11T09:00:00Z"));
        assertThat(careEnded.isCareEnded(client)).isTrue();
        assertThat(jdbc.sql("SELECT ended_at FROM staff.care_ended_client WHERE client_id = :id").param("id", client)
                .query(java.sql.Timestamp.class).single().toInstant())
                .as("first record wins").isEqualTo(java.time.Instant.parse("2026-11-10T14:00:00Z"));
    }

    @Autowired
    private JdbcClient jdbc;

    @Test
    @DisplayName("an aide with languages (JSONB) and assignments is saved and loaded")
    void aideRoundTrip() {
        UUID client = UUID.randomUUID();
        Aide aide = Aide.hire("Rosa Diaz", Set.of(LanguageCode.ENGLISH, LanguageCode.of("es")));
        aide.assignClient(new AssignableClient(client, true));
        repository.save(aide);

        Aide loaded = repository.findById(aide.id()).orElseThrow();
        assertThat(loaded.languages()).containsExactlyInAnyOrder(LanguageCode.ENGLISH, LanguageCode.of("es"));
        assertThat(loaded.assignedClients()).containsExactly(client);
        assertThat(loaded.isActive()).isTrue();
        assertThat(jdbc.sql("SELECT languages::text FROM staff.aide WHERE id = :id").param("id", aide.id().value())
                .query(String.class).single()).isEqualTo("{\"codes\": [\"en\", \"es\"]}");
    }

    @Test
    @DisplayName("aides holding a client are found by that client")
    void findByAssignedClient() {
        UUID client = UUID.randomUUID();
        Aide rosa = Aide.hire("Rosa Diaz", Set.of(LanguageCode.ENGLISH));
        Aide li = Aide.hire("Li Wei", Set.of(LanguageCode.of("zh")));
        Aide other = Aide.hire("Sam Cole", Set.of(LanguageCode.ENGLISH));
        rosa.assignClient(new AssignableClient(client, true));
        li.assignClient(new AssignableClient(client, true));
        repository.save(rosa);
        repository.save(li);
        repository.save(other);

        assertThat(repository.findByAssignedClient(client)).extracting(Aide::id)
                .containsExactlyInAnyOrder(rosa.id(), li.id());
    }

    @Test
    @DisplayName("saving a stale aide fails with ConcurrentUpdateException")
    void staleAide() {
        Aide aide = Aide.hire("Rosa Diaz", Set.of(LanguageCode.ENGLISH));
        repository.save(aide);
        Aide first = repository.findById(aide.id()).orElseThrow();
        Aide second = repository.findById(aide.id()).orElseThrow();
        first.deactivate();
        repository.save(first);
        assertThat(repository.findById(aide.id()).orElseThrow().version()).isEqualTo(1);

        second.assignClient(new AssignableClient(UUID.randomUUID(), true));
        assertThatThrownBy(() -> repository.save(second)).isInstanceOf(ConcurrentUpdateException.class);
        assertThat(repository.findById(aide.id()).orElseThrow().assignedClients()).isEmpty();
    }

    @Test
    @DisplayName("a nurse with a supervisor and on-call status is saved and loaded; stale saves fail")
    void nurse() {
        Nurse boss = Nurse.hire("Sam Lee", "6175550188", null);
        repository.save(boss);
        Nurse nina = Nurse.hire("Nina Park", null, "nina@example.com");
        nina.reportTo(boss.id());
        nina.goOnCall();
        repository.save(nina);

        Nurse loaded = repository.findById(nina.id()).orElseThrow();
        assertThat(loaded.supervisorId()).contains(boss.id());
        assertThat(loaded.isOnCall()).isTrue();
        assertThat(repository.findOnCall()).extracting(Nurse::id).contains(nina.id()).doesNotContain(boss.id());

        Nurse stale = repository.findById(nina.id()).orElseThrow();
        loaded.goOffCall();
        repository.save(loaded);
        stale.changeContact("6175550100", null);
        assertThatThrownBy(() -> repository.save(stale)).isInstanceOf(ConcurrentUpdateException.class);
    }

    @Test
    @DisplayName("staff tables live in the staff schema with no foreign key to another schema")
    void schemaOwnership() {
        assertThat(jdbc.sql("SELECT count(*) FROM information_schema.tables WHERE table_schema = 'staff'")
                .query(Integer.class).single()).isEqualTo(4);
        Integer crossSchemaKeys = jdbc.sql("""
                        SELECT count(*) FROM information_schema.referential_constraints rc
                        JOIN information_schema.table_constraints tc
                          ON tc.constraint_name = rc.unique_constraint_name AND tc.constraint_schema = rc.unique_constraint_schema
                        WHERE rc.constraint_schema IN ('staff', 'client') AND tc.table_schema <> rc.constraint_schema
                        """).query(Integer.class).single();
        assertThat(crossSchemaKeys).isZero();
    }
}
