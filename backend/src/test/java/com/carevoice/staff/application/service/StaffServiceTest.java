package com.carevoice.staff.application.service;

import com.carevoice.client.contract.ClientDirectory;
import com.carevoice.shared.application.exception.NotFoundException;
import com.carevoice.shared.application.port.TransactionRunner;
import com.carevoice.shared.domain.exception.DomainException;
import com.carevoice.staff.domain.model.Aide;
import com.carevoice.staff.domain.model.Nurse;
import com.carevoice.staff.domain.repository.AideRepository;
import com.carevoice.staff.domain.repository.CareEndedClients;
import com.carevoice.staff.domain.repository.NurseRepository;
import com.carevoice.staff.domain.valueobject.AideId;
import com.carevoice.staff.domain.valueobject.NurseId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Care assignment use cases in plain Java: in-memory repositories and a stub ClientDirectory. */
class StaffServiceTest {

    private final UUID activeClient = UUID.randomUUID();
    private final UUID endedClient = UUID.randomUUID();

    private final InMemoryAides aides = new InMemoryAides();
    private final InMemoryNurses nurses = new InMemoryNurses();
    private final ClientDirectory clients = new StubClients(Map.of(activeClient, true, endedClient, false));
    private final TransactionRunner direct = new TransactionRunner() {
        @Override
        public <T> T inTransaction(Supplier<T> work) {
            return work.get();
        }
    };
    private final InMemoryCareEnded careEnded = new InMemoryCareEnded();
    private final StaffService staff = new StaffService(aides, nurses, careEnded, clients, direct);
    private static final Instant ENDED_AT = Instant.parse("2026-11-10T14:00:00Z");

    @Test
    @DisplayName("assigning an aide checks the client through ClientDirectory")
    void assignActiveClient() {
        UUID aide = staff.hireAide("Rosa Diaz", Set.of("en", "es"));
        staff.assignClient(aide, activeClient);
        assertThat(staff.getAide(aide).assignedClients()).containsExactly(activeClient);
        assertThat(staff.canRecordVisit(aide, activeClient)).isTrue();
    }

    @Test
    @DisplayName("assigning an unknown client fails with not found")
    void unknownClient() {
        UUID aide = staff.hireAide("Rosa Diaz", Set.of("en"));
        assertThatThrownBy(() -> staff.assignClient(aide, UUID.randomUUID())).isInstanceOf(NotFoundException.class);
    }

    @Test
    @DisplayName("assigning a client whose care ended fails with CLIENT_NOT_ACTIVE")
    void endedClient() {
        UUID aide = staff.hireAide("Rosa Diaz", Set.of("en"));
        assertThatThrownBy(() -> staff.assignClient(aide, endedClient))
                .isInstanceOf(DomainException.class)
                .satisfies(e -> assertThat(((DomainException) e).code()).isEqualTo("CLIENT_NOT_ACTIVE"));
    }

    @Test
    @DisplayName("releasing a client removes it from every aide and is idempotent")
    void releaseClientIdempotent() {
        UUID rosa = staff.hireAide("Rosa Diaz", Set.of("en"));
        UUID li = staff.hireAide("Li Wei", Set.of("zh"));
        staff.assignClient(rosa, activeClient);
        staff.assignClient(li, activeClient);

        assertThat(staff.releaseClient(activeClient, ENDED_AT)).isEqualTo(2);
        assertThat(staff.releaseClient(activeClient, ENDED_AT)).as("redelivered event changes nothing").isZero();
        assertThat(staff.getAide(rosa).assignedClients()).isEmpty();
        assertThat(staff.getAide(li).assignedClients()).isEmpty();
        assertThat(careEnded.ended).containsExactly(activeClient);
    }

    @Test
    @DisplayName("a stale 'active' snapshot cannot assign a client whose care-ended event was already handled")
    void staleSnapshotAfterReleaseIsRejected() {
        // The race: the assignment read "active" from the client module, but the ClientCareEnded
        // handler ran (and found nothing to release) before the assignment saved.
        UUID aide = staff.hireAide("Rosa Diaz", Set.of("en"));
        staff.releaseClient(activeClient, ENDED_AT);

        assertThatThrownBy(() -> staff.assignClient(aide, activeClient))
                .isInstanceOf(DomainException.class)
                .satisfies(e -> assertThat(((DomainException) e).code()).isEqualTo("CLIENT_NOT_ACTIVE"));
        assertThat(staff.getAide(aide).assignedClients()).isEmpty();
    }

    @Test
    @DisplayName("assignment and release both take the per-client lock first")
    void bothPathsLockTheClient() {
        UUID aide = staff.hireAide("Rosa Diaz", Set.of("en"));
        staff.assignClient(aide, activeClient);
        staff.releaseClient(activeClient, ENDED_AT);
        assertThat(careEnded.locks).containsExactly(activeClient, activeClient);
    }

    @Test
    @DisplayName("a nurse's supervisor must exist")
    void supervisorMustExist() {
        assertThatThrownBy(() -> staff.hireNurse("Nina Park", "6175550199", null, UUID.randomUUID()))
                .isInstanceOf(NotFoundException.class);
        UUID boss = staff.hireNurse("Sam Lee", "6175550188", null, null);
        UUID nina = staff.hireNurse("Nina Park", "6175550199", null, boss);
        assertThat(staff.supervisorOf(nina)).contains(boss);
        assertThat(staff.supervisorOf(boss)).isEmpty();
    }

    @Test
    @DisplayName("the directory finds an on-call nurse and a nurse's alert contact")
    void directoryQueries() {
        UUID nina = staff.hireNurse("Nina Park", null, "nina@example.com", null);
        assertThat(staff.anyOnCallNurse()).isEmpty();
        staff.setOnCall(nina, true);
        assertThat(staff.anyOnCallNurse()).contains(nina);
        assertThat(staff.nurseContact(nina)).hasValueSatisfying(c -> {
            assertThat(c.channel()).isEqualTo("EMAIL");
            assertThat(c.destination()).isEqualTo("nina@example.com");
        });
        assertThat(staff.nurseExists(nina)).isTrue();
        assertThat(staff.nurseExists(UUID.randomUUID())).isFalse();
    }

    // ----- fakes -------------------------------------------------------------

    private record StubClients(Map<UUID, Boolean> active) implements ClientDirectory {
        @Override
        public Optional<ClientSnapshot> findClient(UUID clientId) {
            return Optional.ofNullable(active.get(clientId))
                    .map(a -> new ClientSnapshot(clientId, "Test", "en", a, null));
        }

        @Override
        public List<UpdateRecipient> updateRecipients(UUID clientId) {
            return List.of();
        }
    }

    private static final class InMemoryAides implements AideRepository {
        private final Map<AideId, Aide> store = new HashMap<>();

        @Override
        public void save(Aide aide) {
            store.put(aide.id(), aide);
        }

        @Override
        public Optional<Aide> findById(AideId id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public List<Aide> findByAssignedClient(UUID clientId) {
            return new ArrayList<>(store.values().stream().filter(a -> a.assignedClients().contains(clientId)).toList());
        }
    }

    private static final class InMemoryCareEnded implements CareEndedClients {
        final java.util.Set<UUID> ended = new java.util.LinkedHashSet<>();
        final List<UUID> locks = new ArrayList<>();

        @Override
        public void lockClient(UUID clientId) {
            locks.add(clientId);
        }

        @Override
        public boolean isCareEnded(UUID clientId) {
            return ended.contains(clientId);
        }

        @Override
        public void recordCareEnded(UUID clientId, Instant endedAt) {
            ended.add(clientId);
        }
    }

    private static final class InMemoryNurses implements NurseRepository {
        private final Map<NurseId, Nurse> store = new HashMap<>();

        @Override
        public void save(Nurse nurse) {
            store.put(nurse.id(), nurse);
        }

        @Override
        public Optional<Nurse> findById(NurseId id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public List<Nurse> findOnCall() {
            return store.values().stream().filter(Nurse::isOnCall).toList();
        }
    }
}
