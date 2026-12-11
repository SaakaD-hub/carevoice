package com.carevoice.staff;

import com.carevoice.client.application.dto.RegisterClientCommand;
import com.carevoice.client.application.service.ClientService;
import com.carevoice.client.contract.ClientCareEnded;
import com.carevoice.staff.application.service.StaffService;
import com.carevoice.support.PostgresTestcontainers;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.modulith.events.IncompleteEventPublications;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.modulith.test.ApplicationModuleTest.BootstrapMode;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * Reliable event processing: the staff handler for ClientCareEnded fails once, the publication
 * stays incomplete in event_publication (nothing is lost, nothing half-applied), and resubmitting
 * the incomplete publication completes it. Resubmission uses the same mechanism as
 * spring.modulith.events.republish-outstanding-events-on-restart. Synthetic data only.
 */
@ApplicationModuleTest(mode = BootstrapMode.DIRECT_DEPENDENCIES)
@Import(PostgresTestcontainers.class)
class ClientCareEndedRepublicationTest {

    private static final String LISTENER = "%staff.adapter.in.event.ClientCareEndedListener%";

    @MockitoSpyBean
    private StaffService staff;

    @Autowired
    private ClientService clients;

    @Autowired
    private IncompleteEventPublications incompletePublications;

    @Autowired
    private JdbcClient jdbc;

    /** completion_date of every staff-listener publication for the client (null = incomplete). */
    private List<Timestamp> publications(UUID clientId) {
        return jdbc.sql("""
                        SELECT completion_date FROM event_publication
                        WHERE listener_id LIKE :listener AND serialized_event LIKE :client
                        """)
                .param("listener", LISTENER).param("client", "%" + clientId + "%")
                .query((rs, n) -> rs.getTimestamp("completion_date"))
                .list();
    }

    @Test
    @DisplayName("a failed handler leaves the publication incomplete; resubmission completes it exactly once")
    void failureThenRepublication() {
        UUID clientId = clients.register(new RegisterClientCommand("Margaret Johnson", LocalDate.of(1943, 3, 14), "en",
                "12 Elm St", "Burlington", "MA", "01803"));
        UUID aideId = staff.hireAide("Rosa Diaz", Set.of("en"));
        staff.assignClient(aideId, clientId);

        // First delivery fails (simulated outage), later deliveries run the real code.
        org.mockito.Mockito.doThrow(new IllegalStateException("simulated staff outage"))
                .doCallRealMethod()
                .when(staff).releaseClient(eq(clientId), any());

        clients.endCare(clientId);

        // 1. The handler was invoked and failed.
        await().atMost(Duration.ofSeconds(20))
                .untilAsserted(() -> verify(staff, times(1)).releaseClient(eq(clientId), any()));

        // 2. The publication stays incomplete and the assignment is untouched.
        await().during(Duration.ofSeconds(1)).atMost(Duration.ofSeconds(5)).untilAsserted(() ->
                assertThat(publications(clientId)).singleElement().isNull());
        assertThat(staff.getAide(aideId).assignedClients()).containsExactly(clientId);
        assertThat(jdbc.sql("SELECT count(*) FROM staff.care_ended_client WHERE client_id = :id")
                .param("id", clientId).query(Integer.class).single()).isZero();

        // 3. Resubmit the incomplete publications of this event (what a restart does for all of
        //    them). Only the staff listener's is incomplete: the audit listener already succeeded.
        incompletePublications.resubmitIncompletePublications(publication ->
                publication.getEvent() instanceof ClientCareEnded event && event.clientId().equals(clientId));

        // 4. The second delivery succeeds: same row now complete, assignment released, recorded once.
        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> {
            assertThat(publications(clientId)).singleElement().isNotNull();
            assertThat(staff.getAide(aideId).assignedClients()).isEmpty();
        });
        verify(staff, times(2)).releaseClient(eq(clientId), any());
        assertThat(jdbc.sql("SELECT count(*) FROM staff.care_ended_client WHERE client_id = :id")
                .param("id", clientId).query(Integer.class).single()).isEqualTo(1);
    }
}
