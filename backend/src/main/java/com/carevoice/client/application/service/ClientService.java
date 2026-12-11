package com.carevoice.client.application.service;

import com.carevoice.client.application.dto.AddFamilyContactCommand;
import com.carevoice.client.application.dto.ClientView;
import com.carevoice.client.application.dto.RegisterClientCommand;
import com.carevoice.client.contract.ClientDirectory;
import com.carevoice.client.domain.model.Client;
import com.carevoice.client.domain.model.FamilyContact;
import com.carevoice.client.domain.repository.ClientRepository;
import com.carevoice.client.domain.valueobject.Address;
import com.carevoice.client.domain.valueobject.ClientId;
import com.carevoice.client.domain.valueobject.ContactInfo;
import com.carevoice.client.domain.valueobject.FamilyContactId;
import com.carevoice.shared.application.exception.NotFoundException;
import com.carevoice.shared.application.port.DomainEventPublisher;
import com.carevoice.shared.application.port.TransactionRunner;
import com.carevoice.shared.domain.valueobject.LanguageCode;

import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Use cases for clients and their family contacts. Each method loads the aggregate, asks it to
 * do the work (the rules live in {@link Client}), saves it and publishes its events, all in one
 * local transaction. Also implements the module's published, read-only {@link ClientDirectory}.
 */
public class ClientService implements ClientDirectory {

    private final ClientRepository clients;
    private final DomainEventPublisher events;
    private final TransactionRunner tx;
    private final Clock clock;

    public ClientService(ClientRepository clients, DomainEventPublisher events, TransactionRunner tx, Clock clock) {
        this.clients = clients;
        this.events = events;
        this.tx = tx;
        this.clock = clock;
    }

    public UUID register(RegisterClientCommand cmd) {
        return tx.inTransaction(() -> {
            Client client = Client.register(cmd.fullName(), cmd.dateOfBirth(), LanguageCode.of(cmd.preferredLanguage()),
                    new Address(cmd.street(), cmd.city(), cmd.state(), cmd.zip()), clock);
            saveAndPublish(client);
            return client.id().value();
        });
    }

    public UUID addFamilyContact(UUID clientId, AddFamilyContactCommand cmd) {
        return tx.inTransaction(() -> {
            Client client = load(clientId);
            FamilyContactId contactId = client.addFamilyContact(cmd.name(), cmd.relationship(),
                    LanguageCode.of(cmd.language()), new ContactInfo(cmd.phone(), cmd.email()));
            saveAndPublish(client);
            return contactId.value();
        });
    }

    public void recordConsent(UUID clientId, UUID contactId) {
        change(clientId, c -> c.recordConsent(FamilyContactId.of(contactId)));
    }

    public void withdrawConsent(UUID clientId, UUID contactId) {
        change(clientId, c -> c.withdrawConsent(FamilyContactId.of(contactId)));
    }

    public void makePrimaryContact(UUID clientId, UUID contactId) {
        change(clientId, c -> c.makePrimaryContact(FamilyContactId.of(contactId)));
    }

    public void removeFamilyContact(UUID clientId, UUID contactId) {
        change(clientId, c -> c.removeFamilyContact(FamilyContactId.of(contactId)));
    }

    public void assignPrimaryNurse(UUID clientId, UUID nurseId) {
        change(clientId, c -> c.assignPrimaryNurse(nurseId));
    }

    public void moveTo(UUID clientId, String street, String city, String state, String zip) {
        change(clientId, c -> c.moveTo(new Address(street, city, state, zip)));
    }

    public void endCare(UUID clientId) {
        change(clientId, c -> c.endCare(clock));
    }

    public ClientView get(UUID clientId) {
        return tx.inTransaction(() -> ClientView.from(load(clientId)));
    }

    // ----- ClientDirectory (published to other modules, read-only) -------

    @Override
    public Optional<ClientSnapshot> findClient(UUID clientId) {
        return tx.inTransaction(() -> clients.findById(ClientId.of(clientId)).map(c ->
                new ClientSnapshot(c.id().value(), c.firstName(), c.preferredLanguage().code(), c.isActive(),
                        c.primaryNurseId().orElse(null))));
    }

    @Override
    public List<UpdateRecipient> updateRecipients(UUID clientId) {
        return tx.inTransaction(() -> clients.findById(ClientId.of(clientId))
                .filter(Client::isActive)
                .map(c -> c.updateRecipients().stream().map(ClientService::toRecipient).toList())
                .orElse(List.of()));
    }

    private static UpdateRecipient toRecipient(FamilyContact contact) {
        ContactInfo info = contact.contactInfo();
        return new UpdateRecipient(contact.id().value(), contact.name(), contact.language().code(),
                info.prefersSms() ? "SMS" : "EMAIL", info.preferredDestination());
    }

    // ----- helpers ---------------------------------------------------------

    private void change(UUID clientId, Consumer<Client> action) {
        tx.inTransaction(() -> {
            Client client = load(clientId);
            action.accept(client);
            saveAndPublish(client);
        });
    }

    private Client load(UUID clientId) {
        return clients.findById(ClientId.of(clientId)).orElseThrow(() -> new NotFoundException("Client", clientId));
    }

    private void saveAndPublish(Client client) {
        clients.save(client);
        events.publishAll(client.pullEvents());
    }
}
