package com.carevoice.client;

import com.carevoice.client.application.dto.RegisterClientCommand;
import com.carevoice.client.application.service.ClientService;
import com.carevoice.client.contract.ClientCareEnded;
import com.carevoice.client.contract.ClientDirectory;
import com.carevoice.client.contract.ClientRegistered;
import com.carevoice.support.PostgresTestcontainers;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.modulith.test.Scenario;

import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The client module bootstrapped on its own (plus the shared kernel) against an isolated
 * PostgreSQL. Checks the events it publishes. Synthetic data only.
 */
@ApplicationModuleTest
@Import(PostgresTestcontainers.class)
class ClientModuleTest {

    @Autowired
    private ClientService clients;

    @Autowired
    private ClientDirectory directory;

    private static RegisterClientCommand margaret() {
        return new RegisterClientCommand("Margaret Johnson", LocalDate.of(1943, 3, 14), "en",
                "12 Elm St", "Burlington", "MA", "01803");
    }

    @Test
    @DisplayName("registering a client publishes ClientRegistered with the new client's ID")
    void registerPublishesEvent(Scenario scenario) {
        scenario.stimulate(() -> clients.register(margaret()))
                .andWaitForEventOfType(ClientRegistered.class)
                .toArriveAndVerify((event, clientId) -> assertThat(event.clientId()).isEqualTo(clientId));
    }

    @Test
    @DisplayName("ending care publishes ClientCareEnded and the directory reports the client inactive")
    void endCarePublishesEvent(Scenario scenario) {
        UUID clientId = clients.register(margaret());

        scenario.stimulate(() -> clients.endCare(clientId))
                .andWaitForEventOfType(ClientCareEnded.class)
                .matching(event -> event.clientId().equals(clientId))
                .toArriveAndVerify(event -> assertThat(directory.findClient(clientId))
                        .hasValueSatisfying(snapshot -> assertThat(snapshot.active()).isFalse()));
    }

    @Test
    @DisplayName("the directory offers only consented contacts of an active client")
    void directoryRecipients() {
        UUID clientId = clients.register(margaret());
        UUID ana = clients.addFamilyContact(clientId, new com.carevoice.client.application.dto.AddFamilyContactCommand(
                "Ana Johnson", "daughter", "es", "6175550101", null));
        clients.addFamilyContact(clientId, new com.carevoice.client.application.dto.AddFamilyContactCommand(
                "Tom Johnson", "son", "en", null, "tom@example.com"));
        assertThat(directory.updateRecipients(clientId)).isEmpty();

        clients.recordConsent(clientId, ana);
        assertThat(directory.updateRecipients(clientId)).singleElement().satisfies(r -> {
            assertThat(r.contactId()).isEqualTo(ana);
            assertThat(r.language()).isEqualTo("es");
            assertThat(r.channel()).isEqualTo("SMS");
        });
        assertThat(directory.findClient(clientId)).hasValueSatisfying(s -> {
            assertThat(s.firstName()).isEqualTo("Margaret");
            assertThat(s.active()).isTrue();
        });
    }
}
