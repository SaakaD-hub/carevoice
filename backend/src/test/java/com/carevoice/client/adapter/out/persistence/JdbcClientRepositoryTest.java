package com.carevoice.client.adapter.out.persistence;

import com.carevoice.client.domain.model.Client;
import com.carevoice.client.domain.valueobject.Address;
import com.carevoice.client.domain.valueobject.ContactInfo;
import com.carevoice.client.domain.valueobject.FamilyContactId;
import com.carevoice.shared.application.exception.ConcurrentUpdateException;
import com.carevoice.shared.domain.valueobject.LanguageCode;
import com.carevoice.support.PostgresTestcontainers;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.jdbc.JdbcTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Real PostgreSQL 16 (Testcontainers) with Flyway V1 to V4 applied. Synthetic data. */
@JdbcTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({PostgresTestcontainers.class, JdbcClientRepository.class})
class JdbcClientRepositoryTest {

    private final Clock clock = Clock.fixed(Instant.parse("2026-11-10T14:00:00Z"), ZoneOffset.UTC);

    @Autowired
    private JdbcClientRepository repository;

    @Autowired
    private JdbcClient jdbc;

    private Client newClient() {
        return Client.register("Margaret Johnson", LocalDate.of(1943, 3, 14), LanguageCode.ENGLISH,
                new Address("12 Elm St", "Burlington", "MA", "01803"), clock);
    }

    @Test
    @DisplayName("a client and its family contacts are saved and loaded as one aggregate")
    void roundTrip() {
        Client client = newClient();
        FamilyContactId ana = client.addFamilyContact("Ana Johnson", "daughter", LanguageCode.of("es"),
                new ContactInfo("6175550101", null));
        client.addFamilyContact("Tom Johnson", "son", LanguageCode.ENGLISH, new ContactInfo(null, "tom@example.com"));
        client.recordConsent(ana);
        UUID nurse = UUID.randomUUID();
        client.assignPrimaryNurse(nurse);
        repository.save(client);

        Client loaded = repository.findById(client.id()).orElseThrow();
        assertThat(loaded.fullName()).isEqualTo("Margaret Johnson");
        assertThat(loaded.address()).isEqualTo(client.address());
        assertThat(loaded.primaryNurseId()).contains(nurse);
        assertThat(loaded.contacts()).extracting(c -> c.name()).containsExactly("Ana Johnson", "Tom Johnson");
        assertThat(loaded.findContact(ana).orElseThrow().isPrimary()).isTrue();
        assertThat(loaded.updateRecipients()).hasSize(1);
        assertThat(loaded.version()).isZero();
        assertThat(loaded.peekEvents()).as("restore raises no events").isEmpty();
    }

    @Test
    @DisplayName("each successful save increments the version")
    void versionIncrements() {
        Client client = newClient();
        repository.save(client);
        Client v0 = repository.findById(client.id()).orElseThrow();
        v0.assignPrimaryNurse(UUID.randomUUID());
        repository.save(v0);
        assertThat(repository.findById(client.id()).orElseThrow().version()).isEqualTo(1);
    }

    @Test
    @DisplayName("saving a stale copy fails with ConcurrentUpdateException and changes nothing")
    void staleSaveRejected() {
        Client client = newClient();
        repository.save(client);
        Client first = repository.findById(client.id()).orElseThrow();
        Client second = repository.findById(client.id()).orElseThrow();

        UUID firstNurse = UUID.randomUUID();
        first.assignPrimaryNurse(firstNurse);
        repository.save(first);

        second.assignPrimaryNurse(UUID.randomUUID());
        assertThatThrownBy(() -> repository.save(second)).isInstanceOf(ConcurrentUpdateException.class);
        assertThat(repository.findById(client.id()).orElseThrow().primaryNurseId()).contains(firstNurse);
    }

    @Test
    @DisplayName("an unknown client is not found")
    void notFound() {
        assertThat(repository.findById(com.carevoice.client.domain.valueobject.ClientId.newId())).isEmpty();
    }

    @Test
    @DisplayName("client tables live in the client schema and the V1 public tables are untouched")
    void schemaOwnership() {
        assertThat(jdbc.sql("SELECT count(*) FROM information_schema.tables WHERE table_schema = 'client'")
                .query(Integer.class).single()).isEqualTo(2);
        assertThat(jdbc.sql("SELECT count(*) FROM information_schema.tables WHERE table_schema = 'public' AND table_name = 'client'")
                .query(Integer.class).single()).isEqualTo(1);
    }
}
