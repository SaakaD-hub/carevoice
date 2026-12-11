package com.carevoice.staff;

import com.carevoice.client.application.dto.RegisterClientCommand;
import com.carevoice.client.application.service.ClientService;
import com.carevoice.client.contract.ClientDirectory;
import com.carevoice.client.contract.ClientDirectory.ClientSnapshot;
import com.carevoice.shared.domain.exception.DomainException;
import com.carevoice.staff.application.service.StaffService;
import com.carevoice.staff.domain.repository.CareEndedClients;
import com.carevoice.support.PostgresTestcontainers;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.modulith.test.ApplicationModuleTest.BootstrapMode;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.doReturn;

/**
 * Aide assignment racing with the end of a client's care, on a real PostgreSQL.
 * Invariant: once care has ended and the ClientCareEnded handler has run, no aide holds the client.
 * Synthetic data only.
 */
@ApplicationModuleTest(mode = BootstrapMode.DIRECT_DEPENDENCIES)
@Import(PostgresTestcontainers.class)
class CareAssignmentConcurrencyTest {

    private static final String LISTENER = "%staff.adapter.in.event.ClientCareEndedListener%";

    @Autowired
    private StaffService staff;

    @Autowired
    private ClientService clients;

    // Spy on the client module's published directory, to replay a stale "active" answer.
    @MockitoSpyBean
    private ClientDirectory directory;

    @Autowired
    private CareEndedClients careEnded;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private JdbcClient jdbc;

    private UUID registerClient() {
        return clients.register(new RegisterClientCommand("Margaret Johnson", LocalDate.of(1943, 3, 14), "en",
                "12 Elm St", "Burlington", "MA", "01803"));
    }

    private void awaitReleaseHandled(UUID clientId) {
        await().atMost(Duration.ofSeconds(20)).until(() -> jdbc.sql("""
                        SELECT count(*) FROM event_publication
                        WHERE listener_id LIKE :listener AND serialized_event LIKE :client AND completion_date IS NOT NULL
                        """)
                .param("listener", LISTENER).param("client", "%" + clientId + "%")
                .query(Integer.class).single() == 1);
    }

    @Test
    @DisplayName("assignment and end of care run concurrently 25 times; an ended client never keeps an assignment")
    void concurrentAssignAndEndCare() throws Exception {
        for (int round = 0; round < 25; round++) {
            UUID clientId = registerClient();
            UUID aideId = staff.hireAide("Rosa Diaz", Set.of("en"));
            CountDownLatch start = new CountDownLatch(1);

            CompletableFuture<Void> assign = CompletableFuture.runAsync(() -> {
                awaitLatch(start);
                try {
                    staff.assignClient(aideId, clientId);
                } catch (DomainException e) {
                    assertThat(e.code()).isEqualTo("CLIENT_NOT_ACTIVE");
                }
            });
            CompletableFuture<Void> end = CompletableFuture.runAsync(() -> {
                awaitLatch(start);
                clients.endCare(clientId);
            });
            start.countDown();
            CompletableFuture.allOf(assign, end).get(30, TimeUnit.SECONDS);

            awaitReleaseHandled(clientId);
            assertThat(staff.getAide(aideId).assignedClients()).as("round %d", round).doesNotContain(clientId);
            assertThat(staff.canRecordVisit(aideId, clientId)).isFalse();
        }
    }

    @Test
    @DisplayName("a stale 'active' answer from the client module cannot assign a client whose care ended")
    void staleDirectoryAnswerIsRejected() {
        UUID clientId = registerClient();
        UUID aideId = staff.hireAide("Rosa Diaz", Set.of("en"));
        clients.endCare(clientId);
        awaitReleaseHandled(clientId);

        // Replays the race: the directory answers as it would have just before care ended.
        doReturn(Optional.of(new ClientSnapshot(clientId, "Margaret", "en", true, null)))
                .when(directory).findClient(clientId);

        assertThatThrownBy(() -> staff.assignClient(aideId, clientId))
                .isInstanceOf(DomainException.class)
                .satisfies(e -> assertThat(((DomainException) e).code()).isEqualTo("CLIENT_NOT_ACTIVE"));
        assertThat(staff.getAide(aideId).assignedClients()).isEmpty();
    }

    @Test
    @DisplayName("assignment waits while the client's lock is held by a release in progress")
    void assignmentWaitsForTheClientLock() throws Exception {
        UUID clientId = registerClient();
        UUID aideId = staff.hireAide("Rosa Diaz", Set.of("en"));
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);

        CompletableFuture<Void> holder = CompletableFuture.runAsync(() -> tx.executeWithoutResult(status -> {
            careEnded.lockClient(clientId);
            locked.countDown();
            awaitLatch(release);
        }));
        assertThat(locked.await(10, TimeUnit.SECONDS)).isTrue();

        CompletableFuture<Void> assign = CompletableFuture.runAsync(() -> staff.assignClient(aideId, clientId));
        Thread.sleep(500);
        assertThat(assign).as("blocked on the per-client lock").isNotDone();

        release.countDown();
        holder.get(10, TimeUnit.SECONDS);
        assign.get(10, TimeUnit.SECONDS);
        assertThat(staff.getAide(aideId).assignedClients()).containsExactly(clientId);
    }

    private static void awaitLatch(CountDownLatch latch) {
        try {
            if (!latch.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("latch timed out");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
