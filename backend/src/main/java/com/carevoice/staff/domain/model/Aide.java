package com.carevoice.staff.domain.model;

import com.carevoice.shared.domain.model.AggregateRoot;
import com.carevoice.shared.domain.model.Guard;
import com.carevoice.shared.domain.valueobject.LanguageCode;
import com.carevoice.staff.domain.valueobject.AideId;
import com.carevoice.staff.domain.valueobject.AssignableClient;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/**
 * A home care aide. Aggregate root.
 * <p>
 * Rules: an aide speaks at least one supported language; only an active aide can be assigned
 * clients (AIDE_INACTIVE), and only clients whose care is active (CLIENT_NOT_ACTIVE);
 * deactivating an aide removes all assignments; an aide can record visits only for clients
 * assigned to them while active. Releasing a client that is not assigned does nothing, which
 * makes the care-ended handler idempotent.
 */
public final class Aide extends AggregateRoot<AideId> {

    private final AideId id;
    private final String name;
    private final Set<LanguageCode> languages;
    private boolean active;
    private final Set<UUID> assignedClients;
    private final int version;

    private Aide(AideId id, String name, Set<LanguageCode> languages, boolean active, Set<UUID> assignedClients,
                 int version) {
        this.id = Guard.notNull(id, "id");
        this.name = Guard.maxLength(Guard.notBlank(name, "name"), 120, "name");
        this.languages = new LinkedHashSet<>(Guard.notEmpty(languages, "languages"));
        this.active = active;
        this.assignedClients = new LinkedHashSet<>(Guard.notNull(assignedClients, "assigned clients"));
        this.version = version;
    }

    public static Aide hire(String name, Set<LanguageCode> languages) {
        return new Aide(AideId.newId(), name, languages, true, Set.of(), 0);
    }

    public static Aide restore(AideId id, String name, Set<LanguageCode> languages, boolean active,
                               Set<UUID> assignedClients, int version) {
        return new Aide(id, name, languages, active, assignedClients, version);
    }

    public void assignClient(AssignableClient client) {
        Guard.notNull(client, "client");
        Guard.isTrue(active, "AIDE_INACTIVE", "An inactive aide cannot be assigned clients");
        Guard.isTrue(client.active(), "CLIENT_NOT_ACTIVE", "Care has ended for this client; it cannot be assigned");
        assignedClients.add(client.clientId());
    }

    /** Removes a client from this aide. Returns false (and changes nothing) if it was not assigned. */
    public boolean releaseClient(UUID clientId) {
        return assignedClients.remove(Guard.notNull(clientId, "client id"));
    }

    public void deactivate() {
        this.active = false;
        assignedClients.clear();
    }

    /** The accountability check behind every visit record. */
    public boolean canRecordVisitFor(UUID clientId) {
        return active && assignedClients.contains(clientId);
    }

    @Override
    public AideId id() {
        return id;
    }

    public String name() {
        return name;
    }

    public Set<LanguageCode> languages() {
        return Set.copyOf(languages);
    }

    public boolean isActive() {
        return active;
    }

    public Set<UUID> assignedClients() {
        return Set.copyOf(assignedClients);
    }

    public int version() {
        return version;
    }
}
