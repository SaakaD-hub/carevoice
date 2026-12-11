package com.carevoice.client.domain.model;

import com.carevoice.client.contract.ClientCareEnded;
import com.carevoice.client.contract.ClientRegistered;
import com.carevoice.client.domain.valueobject.Address;
import com.carevoice.client.domain.valueobject.ContactInfo;
import com.carevoice.client.domain.valueobject.FamilyContactId;
import com.carevoice.shared.domain.exception.DomainException;
import com.carevoice.shared.domain.valueobject.LanguageCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Client aggregate rules. Synthetic data only. Ported from the reference ClientTest and extended. */
class ClientTest {

    private static final Instant NOW = Instant.parse("2026-11-10T14:00:00Z");
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private Client client;

    @BeforeEach
    void setUp() {
        client = Client.register("Margaret Johnson", LocalDate.of(1943, 3, 14), LanguageCode.ENGLISH,
                new Address("12 Elm St", "Burlington", "MA", "01803"), clock);
    }

    private static String code(Throwable t) {
        return ((DomainException) t).code();
    }

    @Test
    @DisplayName("registering raises ClientRegistered with the client ID and the clock's time")
    void registerRaisesEvent() {
        assertThat(client.peekEvents()).singleElement().isInstanceOfSatisfying(ClientRegistered.class, e -> {
            assertThat(e.clientId()).isEqualTo(client.id().value());
            assertThat(e.occurredAt()).isEqualTo(NOW);
        });
        assertThat(client.isActive()).isTrue();
        assertThat(client.version()).isZero();
    }

    @Test
    @DisplayName("a name is required and is at most 120 characters")
    void nameRules() {
        Address address = new Address("1 Main St", "Boston", "MA", "02101");
        assertThatThrownBy(() -> Client.register(" ", LocalDate.of(1950, 1, 1), LanguageCode.ENGLISH, address, clock))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Client.register("x".repeat(121), LocalDate.of(1950, 1, 1), LanguageCode.ENGLISH, address, clock))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("date of birth must be in the past")
    void birthDateInPast() {
        Address address = new Address("1 Main St", "Boston", "MA", "02101");
        assertThatThrownBy(() -> Client.register("Baby Future", LocalDate.of(2030, 1, 1), LanguageCode.ENGLISH, address, clock))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Client.register("Born Today", LocalDate.of(2026, 11, 10), LanguageCode.ENGLISH, address, clock))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("the first family contact becomes primary and starts without consent")
    void firstContactIsPrimaryWithoutConsent() {
        FamilyContactId id = client.addFamilyContact("Ana Johnson", "daughter", LanguageCode.of("es"),
                new ContactInfo("617-555-0101", null));
        FamilyContact contact = client.findContact(id).orElseThrow();
        assertThat(contact.isPrimary()).isTrue();
        assertThat(contact.hasConsented()).isFalse();
        assertThat(client.updateRecipients()).as("no updates before consent").isEmpty();
    }

    @Test
    @DisplayName("only consented contacts receive updates, and consent can be withdrawn")
    void onlyConsentedContactsReceiveUpdates() {
        FamilyContactId ana = client.addFamilyContact("Ana Johnson", "daughter", LanguageCode.of("es"),
                new ContactInfo("6175550101", null));
        client.addFamilyContact("Tom Johnson", "son", LanguageCode.ENGLISH, new ContactInfo(null, "tom@example.com"));
        client.recordConsent(ana);
        assertThat(client.updateRecipients()).extracting(FamilyContact::name).containsExactly("Ana Johnson");

        client.withdrawConsent(ana);
        assertThat(client.updateRecipients()).isEmpty();
    }

    @Test
    @DisplayName("removing the primary contact promotes the next one")
    void removingPrimaryPromotesNext() {
        FamilyContactId ana = client.addFamilyContact("Ana Johnson", "daughter", LanguageCode.ENGLISH,
                new ContactInfo("6175550101", null));
        FamilyContactId tom = client.addFamilyContact("Tom Johnson", "son", LanguageCode.ENGLISH,
                new ContactInfo("6175550102", null));
        client.removeFamilyContact(ana);
        assertThat(client.findContact(tom).orElseThrow().isPrimary()).isTrue();
    }

    @Test
    @DisplayName("making a contact primary leaves exactly one primary")
    void exactlyOnePrimary() {
        client.addFamilyContact("Ana Johnson", "daughter", LanguageCode.ENGLISH, new ContactInfo("6175550101", null));
        FamilyContactId tom = client.addFamilyContact("Tom Johnson", "son", LanguageCode.ENGLISH,
                new ContactInfo("6175550102", null));
        client.makePrimaryContact(tom);
        assertThat(client.contacts()).filteredOn(FamilyContact::isPrimary)
                .extracting(FamilyContact::id).containsExactly(tom);
    }

    @Test
    @DisplayName("a client cannot have more than five family contacts")
    void contactLimit() {
        for (int i = 0; i < 5; i++) {
            client.addFamilyContact("Person " + i, "relative", LanguageCode.ENGLISH, new ContactInfo("617555010" + i, null));
        }
        assertThatThrownBy(() -> client.addFamilyContact("One more", "friend", LanguageCode.ENGLISH,
                new ContactInfo("6175550199", null)))
                .isInstanceOf(DomainException.class)
                .satisfies(e -> assertThat(code(e)).isEqualTo("TOO_MANY_CONTACTS"));
    }

    @Test
    @DisplayName("two family contacts cannot have the same name")
    void noDuplicateNames() {
        client.addFamilyContact("Ana Johnson", "daughter", LanguageCode.ENGLISH, new ContactInfo("6175550101", null));
        assertThatThrownBy(() -> client.addFamilyContact(" ana johnson ", "niece", LanguageCode.ENGLISH,
                new ContactInfo("6175550109", null)))
                .isInstanceOf(DomainException.class)
                .satisfies(e -> assertThat(code(e)).isEqualTo("DUPLICATE_CONTACT"));
    }

    @Test
    @DisplayName("an unknown family contact is reported with CONTACT_NOT_FOUND")
    void unknownContact() {
        assertThatThrownBy(() -> client.recordConsent(FamilyContactId.newId()))
                .isInstanceOf(DomainException.class)
                .satisfies(e -> assertThat(code(e)).isEqualTo("CONTACT_NOT_FOUND"));
    }

    @Test
    @DisplayName("a primary nurse can be assigned")
    void primaryNurse() {
        UUID nurse = UUID.randomUUID();
        client.assignPrimaryNurse(nurse);
        assertThat(client.primaryNurseId()).contains(nurse);
    }

    @Test
    @DisplayName("ending care sets CARE_ENDED and raises ClientCareEnded")
    void endCareRaisesEvent() {
        client.pullEvents();
        client.endCare(clock);
        assertThat(client.status()).isEqualTo(ClientStatus.CARE_ENDED);
        assertThat(client.isActive()).isFalse();
        assertThat(client.pullEvents()).singleElement().isInstanceOfSatisfying(ClientCareEnded.class,
                e -> assertThat(e.clientId()).isEqualTo(client.id().value()));
    }

    @Test
    @DisplayName("after care ends any change fails with CLIENT_CARE_ENDED")
    void endedCareIsReadOnly() {
        FamilyContactId ana = client.addFamilyContact("Ana Johnson", "daughter", LanguageCode.ENGLISH,
                new ContactInfo("6175550101", null));
        client.endCare(clock);

        assertThatThrownBy(() -> client.assignPrimaryNurse(UUID.randomUUID()))
                .satisfies(e -> assertThat(code(e)).isEqualTo("CLIENT_CARE_ENDED"));
        assertThatThrownBy(() -> client.moveTo(new Address("2 Oak St", "Boston", "MA", "02101")))
                .satisfies(e -> assertThat(code(e)).isEqualTo("CLIENT_CARE_ENDED"));
        assertThatThrownBy(() -> client.addFamilyContact("Tom Johnson", "son", LanguageCode.ENGLISH,
                new ContactInfo("6175550102", null)))
                .satisfies(e -> assertThat(code(e)).isEqualTo("CLIENT_CARE_ENDED"));
        assertThatThrownBy(() -> client.recordConsent(ana))
                .satisfies(e -> assertThat(code(e)).isEqualTo("CLIENT_CARE_ENDED"));
        assertThatThrownBy(() -> client.removeFamilyContact(ana))
                .satisfies(e -> assertThat(code(e)).isEqualTo("CLIENT_CARE_ENDED"));
        assertThatThrownBy(() -> client.endCare(clock))
                .satisfies(e -> assertThat(code(e)).isEqualTo("CLIENT_CARE_ENDED"));
    }

    @Test
    @DisplayName("consent can still be withdrawn after care ended")
    void withdrawConsentAfterCareEnded() {
        FamilyContactId ana = client.addFamilyContact("Ana Johnson", "daughter", LanguageCode.ENGLISH,
                new ContactInfo("6175550101", null));
        client.recordConsent(ana);
        client.endCare(clock);
        client.withdrawConsent(ana);
        assertThat(client.findContact(ana).orElseThrow().hasConsented()).isFalse();
    }

    @Test
    @DisplayName("the first name is used for friendly messages")
    void firstName() {
        assertThat(client.firstName()).isEqualTo("Margaret");
    }
}
