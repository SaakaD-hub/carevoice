package com.carevoice.client.domain.model;

import com.carevoice.client.domain.valueobject.ContactInfo;
import com.carevoice.client.domain.valueobject.FamilyContactId;
import com.carevoice.shared.domain.model.Guard;
import com.carevoice.shared.domain.valueobject.LanguageCode;

/**
 * A family member who may receive updates about a client. Entity inside the Client aggregate:
 * its state changes only through {@link Client}, which is why the constructor and mutators are
 * package-private.
 */
public final class FamilyContact {

    private final FamilyContactId id;
    private final String name;
    private final String relationship;
    private LanguageCode language;
    private ContactInfo contactInfo;
    private boolean primary;
    private boolean consented;

    FamilyContact(FamilyContactId id, String name, String relationship, LanguageCode language,
                  ContactInfo contactInfo, boolean primary, boolean consented) {
        this.id = Guard.notNull(id, "id");
        this.name = Guard.maxLength(Guard.notBlank(name, "name"), 120, "name");
        this.relationship = Guard.maxLength(Guard.notBlank(relationship, "relationship"), 40, "relationship");
        this.language = Guard.notNull(language, "language");
        this.contactInfo = Guard.notNull(contactInfo, "contact info");
        this.primary = primary;
        this.consented = consented;
    }

    void grantConsent() {
        this.consented = true;
    }

    void withdrawConsent() {
        this.consented = false;
    }

    void markPrimary(boolean primary) {
        this.primary = primary;
    }

    void changeContactInfo(ContactInfo contactInfo) {
        this.contactInfo = Guard.notNull(contactInfo, "contact info");
    }

    void changeLanguage(LanguageCode language) {
        this.language = Guard.notNull(language, "language");
    }

    /** Updates go only to contacts who said yes. */
    public boolean mayReceiveUpdates() {
        return consented;
    }

    public FamilyContactId id() {
        return id;
    }

    public String name() {
        return name;
    }

    public String relationship() {
        return relationship;
    }

    public LanguageCode language() {
        return language;
    }

    public ContactInfo contactInfo() {
        return contactInfo;
    }

    public boolean isPrimary() {
        return primary;
    }

    public boolean hasConsented() {
        return consented;
    }
}
