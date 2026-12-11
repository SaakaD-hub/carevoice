package com.carevoice.staff;

import com.carevoice.client.application.dto.RegisterClientCommand;
import com.carevoice.client.application.service.ClientService;
import com.carevoice.client.contract.ClientCareEnded;
import com.carevoice.shared.domain.exception.DomainException;
import com.carevoice.staff.application.service.StaffService;
import com.carevoice.support.PostgresTestcontainers;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.modulith.test.ApplicationModuleTest.BootstrapMode;
import org.springframework.modulith.test.AssertablePublishedEvents;
import org.springframework.modulith.test.Scenario;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

/**
 * Staff bootstrapped with its direct dependency (client, through its contract) against an
 * isolated PostgreSQL. Proves the care-assignment flow end to end:
 * ClientCareEnded is published by client, handled by staff in its own transaction, and the
 * listener's row in event_publication is marked complete. Synthetic data only.
 */
@ApplicationModuleTest(mode = BootstrapMode.DIRECT_DEPENDENCIES)
@Import(PostgresTestcontainers.class)
class StaffModuleTest {

    private static final String LISTENER = "%staff.adapter.in.event.ClientCareEndedListener%";

    @Autowired
    private StaffService staff;

    // Test setup only: production staff code reaches client through ClientDirectory and events.
    @Autowired
    private ClientService clients;

    @Autowired
    private JdbcClient jdbc;

    private UUID registerClient() {
        return clients.register(new RegisterClientCommand("Margaret Johnson", LocalDate.of(1943, 3, 14), "en",
                "12 Elm St", "Burlington", "MA", "01803"));
    }

    private Instant completionOf(UUID clientId) {
        return jdbc.sql("""
                        SELECT completion_date FROM event_publication
                        WHERE listener_id LIKE :listener AND serialized_event LIKE :client
                        """)
                .param("listener", LISTENER)
                .param("client", "%" + clientId + "%")
                .query((rs, n) -> rs.getTimestamp("completion_date") == null ? null : rs.getTimestamp("completion_date").toInstant())
                .single();
    }

    @Test
    @DisplayName("ending care publishes ClientCareEnded, staff releases the assignments, and the publication completes")
    void careEndedReleasesAssignments(Scenario scenario, AssertablePublishedEvents events) {
        UUID clientId = registerClient();
        UUID rosa = staff.hireAide("Rosa Diaz", Set.of("en", "es"));
        UUID li = staff.hireAide("Li Wei", Set.of("zh"));
        staff.assignClient(rosa, clientId);
        staff.assignClient(li, clientId);
        assertThat(staff.canRecordVisit(rosa, clientId)).isTrue();

        scenario.stimulate(() -> clients.endCare(clientId))
                .andWaitAtMost(Duration.ofSeconds(20))
                .andWaitForStateChange(
                        () -> staff.getAide(rosa).assignedClients().isEmpty() && staff.getAide(li).assignedClients().isEmpty(),
                        released -> released)
                .andVerify(released -> assertThat(staff.canRecordVisit(rosa, clientId)).isFalse());

        assertThat(events.ofType(ClientCareEnded.class).matching(e -> e.clientId().equals(clientId))).hasSize(1);
        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> assertThat(completionOf(clientId)).isNotNull());
    }

    @Test
    @DisplayName("a redelivered ClientCareEnded is handled idempotently")
    void redeliveryIsIdempotent(Scenario scenario) {
        UUID clientId = registerClient();
        UUID rosa = staff.hireAide("Rosa Diaz", Set.of("en"));
        staff.assignClient(rosa, clientId);
        ClientCareEnded event = new ClientCareEnded(UUID.randomUUID(), Instant.parse("2026-11-10T14:00:00Z"), clientId);

        scenario.publish(event)
                .andWaitForStateChange(() -> staff.getAide(rosa).assignedClients(), Set::isEmpty)
                .andVerify(assigned -> assertThat(assigned).isEmpty());

        // Same event again: nothing left to release, no error, no version change.
        int versionBefore = staff.getAide(rosa).version();
        scenario.publish(event)
                .andWaitForStateChange(() -> jdbc.sql("""
                                SELECT count(*) FROM event_publication
                                WHERE listener_id LIKE :listener AND serialized_event LIKE :client AND completion_date IS NOT NULL
                                """)
                        .param("listener", LISTENER).param("client", "%" + clientId + "%")
                        .query(Integer.class).single(), completed -> completed == 2)
                .andVerify(completed -> assertThat(staff.getAide(rosa).version()).isEqualTo(versionBefore));
    }

    @Test
    @DisplayName("an aide cannot be assigned a client whose care ended (CLIENT_NOT_ACTIVE)")
    void cannotAssignEndedClient() {
        UUID clientId = registerClient();
        clients.endCare(clientId);
        UUID rosa = staff.hireAide("Rosa Diaz", Set.of("en"));

        assertThatThrownBy(() -> staff.assignClient(rosa, clientId))
                .isInstanceOf(DomainException.class)
                .satisfies(e -> assertThat(((DomainException) e).code()).isEqualTo("CLIENT_NOT_ACTIVE"));
    }
}
