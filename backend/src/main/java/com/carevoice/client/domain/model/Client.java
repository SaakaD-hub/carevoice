package com.carevoice.client.domain.model;

import com.carevoice.client.contract.ClientCareEnded;
import com.carevoice.client.contract.ClientRegistered;
import com.carevoice.client.domain.valueobject.Address;
import com.carevoice.client.domain.valueobject.ClientId;
import com.carevoice.client.domain.valueobject.ContactInfo;
import com.carevoice.client.domain.valueobject.FamilyContactId;
import com.carevoice.shared.domain.exception.DomainException;
import com.carevoice.shared.domain.model.AggregateRoot;
import com.carevoice.shared.domain.model.Guard;
import com.carevoice.shared.domain.valueobject.LanguageCode;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * A person receiving home care. Aggregate root for the client's own details and family contacts.
 * <p>
 * Rules it enforces:
 * <ul>
 *   <li>name is required (max 120 characters) and date of birth is in the past;</li>
 *   <li>a care-ended client cannot be changed (CLIENT_CARE_ENDED), except that consent can
 *       always be withdrawn, because a family's "stop" must never be refused;</li>
 *   <li>at most {@value #MAX_CONTACTS} family contacts with no duplicate names; exactly one is
 *       primary whenever any exist;</li>
 *   <li>only consented contacts are ever offered as update recipients.</li>
 * </ul>
 * {@code version} is the optimistic-lock version loaded from storage; the repository rejects a
 * save when the stored version has moved on.
 */
public final class Client extends AggregateRoot<ClientId> {

    static final int MAX_CONTACTS = 5;

    private final ClientId id;
    private final String fullName;
    private final LocalDate dateOfBirth;
    private LanguageCode preferredLanguage;
    private Address address;
    private ClientStatus status;
    private UUID primaryNurseId;
    private final List<FamilyContact> contacts;
    private final Instant registeredAt;
    private final int version;

    private Client(ClientId id, String fullName, LocalDate dateOfBirth, LanguageCode preferredLanguage,
                   Address address, ClientStatus status, UUID primaryNurseId, List<FamilyContact> contacts,
                   Instant registeredAt, int version) {
        this.id = Guard.notNull(id, "id");
        this.fullName = Guard.maxLength(Guard.notBlank(fullName, "full name"), 120, "full name");
        this.dateOfBirth = Guard.notNull(dateOfBirth, "date of birth");
        this.preferredLanguage = Guard.notNull(preferredLanguage, "preferred language");
        this.address = Guard.notNull(address, "address");
        this.status = Guard.notNull(status, "status");
        this.primaryNurseId = primaryNurseId;
        this.contacts = new ArrayList<>(contacts);
        this.registeredAt = Guard.notNull(registeredAt, "registered at");
        this.version = version;
    }

    /** Factory for a new client. Raises {@link ClientRegistered}. */
    public static Client register(String fullName, LocalDate dateOfBirth, LanguageCode preferredLanguage,
                                  Address address, Clock clock) {
        Instant now = clock.instant();
        if (dateOfBirth != null && !dateOfBirth.isBefore(LocalDate.ofInstant(now, clock.getZone()))) {
            throw new IllegalArgumentException("date of birth must be in the past");
        }
        Client client = new Client(ClientId.newId(), fullName, dateOfBirth, preferredLanguage, address,
                ClientStatus.ACTIVE, null, List.of(), now, 0);
        client.raise(new ClientRegistered(UUID.randomUUID(), now, client.id.value()));
        return client;
    }

    /** Rebuilds a client from storage. Raises no events. */
    public static Client restore(ClientId id, String fullName, LocalDate dateOfBirth, LanguageCode preferredLanguage,
                                 Address address, ClientStatus status, UUID primaryNurseId,
                                 List<FamilyContact> contacts, Instant registeredAt, int version) {
        return new Client(id, fullName, dateOfBirth, preferredLanguage, address, status, primaryNurseId,
                contacts, registeredAt, version);
    }

    /** Lets the persistence adapter rebuild contacts without exposing a public constructor. */
    public static FamilyContact restoreContact(FamilyContactId id, String name, String relationship,
                                               LanguageCode language, ContactInfo contactInfo,
                                               boolean primary, boolean consented) {
        return new FamilyContact(id, name, relationship, language, contactInfo, primary, consented);
    }

    // ----- behaviour ---------------------------------------------------------

    public void moveTo(Address newAddress) {
        ensureActive();
        this.address = Guard.notNull(newAddress, "address");
    }

    public void changePreferredLanguage(LanguageCode language) {
        ensureActive();
        this.preferredLanguage = Guard.notNull(language, "preferred language");
    }

    /**
     * The nurse who owns this client's escalations by default.
     * <p>
     * The nurse ID is not checked against the staff module: client depends on no other module,
     * and staff already depends on client, so a check would create a cycle. If the ID is unknown
     * or the nurse has left, escalation falls back to an on-call nurse.
     */
    public void assignPrimaryNurse(UUID nurseId) {
        ensureActive();
        this.primaryNurseId = Guard.notNull(nurseId, "nurse id");
    }

    /**
     * Adds a family contact. The first contact becomes primary. Consent starts as "no":
     * the agency must record the family's yes before any update is sent.
     */
    public FamilyContactId addFamilyContact(String name, String relationship, LanguageCode language,
                                            ContactInfo contactInfo) {
        ensureActive();
        Guard.isTrue(contacts.size() < MAX_CONTACTS, "TOO_MANY_CONTACTS",
                "A client can have at most " + MAX_CONTACTS + " family contacts");
        String candidate = name == null ? "" : name.strip();
        boolean duplicate = contacts.stream().anyMatch(c -> c.name().equalsIgnoreCase(candidate));
        Guard.isTrue(!duplicate, "DUPLICATE_CONTACT", "A family contact with this name already exists");
        FamilyContact contact = new FamilyContact(FamilyContactId.newId(), name, relationship, language,
                contactInfo, contacts.isEmpty(), false);
        contacts.add(contact);
        return contact.id();
    }

    public void recordConsent(FamilyContactId contactId) {
        ensureActive();
        contact(contactId).grantConsent();
    }

    /** Always allowed, even after care ended: stopping updates is the family's right. */
    public void withdrawConsent(FamilyContactId contactId) {
        contact(contactId).withdrawConsent();
    }

    public void makePrimaryContact(FamilyContactId contactId) {
        ensureActive();
        FamilyContact chosen = contact(contactId);
        contacts.forEach(c -> c.markPrimary(c == chosen));
    }

    public void updateContactDetails(FamilyContactId contactId, ContactInfo contactInfo, LanguageCode language) {
        ensureActive();
        FamilyContact contact = contact(contactId);
        contact.changeContactInfo(contactInfo);
        contact.changeLanguage(language);
    }

    /** Removing the primary contact promotes the next one, so there is always a primary. */
    public void removeFamilyContact(FamilyContactId contactId) {
        ensureActive();
        FamilyContact removed = contact(contactId);
        contacts.remove(removed);
        if (removed.isPrimary() && !contacts.isEmpty()) {
            contacts.get(0).markPrimary(true);
        }
    }

    /** Ends care. Raises {@link ClientCareEnded}; other modules stop work for this client. */
    public void endCare(Clock clock) {
        ensureActive();
        this.status = ClientStatus.CARE_ENDED;
        raise(new ClientCareEnded(UUID.randomUUID(), clock.instant(), id.value()));
    }

    /** Contacts that agreed to receive updates. */
    public List<FamilyContact> updateRecipients() {
        return contacts.stream().filter(FamilyContact::mayReceiveUpdates).toList();
    }

    public boolean isActive() {
        return status == ClientStatus.ACTIVE;
    }

    /** First name only, for friendly family messages. */
    public String firstName() {
        return fullName.split("\\s+")[0];
    }

    private FamilyContact contact(FamilyContactId contactId) {
        return findContact(contactId).orElseThrow(() ->
                new DomainException("CONTACT_NOT_FOUND", "No family contact " + contactId + " for this client"));
    }

    private void ensureActive() {
        Guard.isTrue(isActive(), "CLIENT_CARE_ENDED", "Care has ended for this client; no further changes");
    }

    // ----- read access -------------------------------------------------------

    public Optional<FamilyContact> findContact(FamilyContactId contactId) {
        return contacts.stream().filter(c -> c.id().equals(contactId)).findFirst();
    }

    @Override
    public ClientId id() {
        return id;
    }

    public String fullName() {
        return fullName;
    }

    public LocalDate dateOfBirth() {
        return dateOfBirth;
    }

    public LanguageCode preferredLanguage() {
        return preferredLanguage;
    }

    public Address address() {
        return address;
    }

    public ClientStatus status() {
        return status;
    }

    public Optional<UUID> primaryNurseId() {
        return Optional.ofNullable(primaryNurseId);
    }

    public List<FamilyContact> contacts() {
        return List.copyOf(contacts);
    }

    public Instant registeredAt() {
        return registeredAt;
    }

    public int version() {
        return version;
    }
}
