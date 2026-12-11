package com.carevoice.staff.application.service;

import com.carevoice.client.contract.ClientDirectory;
import com.carevoice.shared.application.exception.NotFoundException;
import com.carevoice.shared.application.port.TransactionRunner;
import com.carevoice.shared.domain.valueobject.LanguageCode;
import com.carevoice.staff.application.dto.AideView;
import com.carevoice.staff.application.dto.NurseView;
import com.carevoice.staff.contract.StaffDirectory;
import com.carevoice.staff.domain.model.Aide;
import com.carevoice.staff.domain.model.Nurse;
import com.carevoice.staff.domain.repository.AideRepository;
import com.carevoice.staff.domain.repository.CareEndedClients;
import com.carevoice.staff.domain.repository.NurseRepository;
import com.carevoice.staff.domain.valueobject.AideId;
import com.carevoice.staff.domain.valueobject.AssignableClient;
import com.carevoice.staff.domain.valueobject.NurseId;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * Use cases for aides and nurses, and the module's published, read-only {@link StaffDirectory}.
 * Rules live in {@link Aide} and {@link Nurse}; this class loads, calls, saves.
 * Reads the client module only through its {@link ClientDirectory} contract.
 */
public class StaffService implements StaffDirectory {

    private final AideRepository aides;
    private final NurseRepository nurses;
    private final CareEndedClients careEnded;
    private final ClientDirectory clients;
    private final TransactionRunner tx;

    public StaffService(AideRepository aides, NurseRepository nurses, CareEndedClients careEnded,
                        ClientDirectory clients, TransactionRunner tx) {
        this.aides = aides;
        this.nurses = nurses;
        this.careEnded = careEnded;
        this.clients = clients;
        this.tx = tx;
    }

    // ----- aides -----------------------------------------------------------

    public UUID hireAide(String name, Set<String> languages) {
        return tx.inTransaction(() -> {
            Set<LanguageCode> codes = languages == null ? Set.of()
                    : languages.stream().map(LanguageCode::of).collect(Collectors.toSet());
            Aide aide = Aide.hire(name, codes);
            aides.save(aide);
            return aide.id().value();
        });
    }

    /**
     * Assigns a client to an aide. 404 if the client does not exist; CLIENT_NOT_ACTIVE if care
     * ended, according to either the client module or staff's own record of ClientCareEnded.
     * <p>
     * Takes the per-client lock first, so it cannot interleave with {@link #releaseClient}: if the
     * release ran first, its record is seen here; if this commits first, the release removes it.
     */
    public void assignClient(UUID aideId, UUID clientId) {
        tx.inTransaction(() -> {
            careEnded.lockClient(clientId);
            Aide aide = loadAide(aideId);
            ClientDirectory.ClientSnapshot client = clients.findClient(clientId)
                    .orElseThrow(() -> new NotFoundException("Client", clientId));
            boolean active = client.active() && !careEnded.isCareEnded(clientId);
            aide.assignClient(new AssignableClient(client.clientId(), active));
            aides.save(aide);
        });
    }

    public void unassignClient(UUID aideId, UUID clientId) {
        changeAide(aideId, aide -> aide.releaseClient(clientId));
    }

    /**
     * Handles the end of a client's care: records it in staff's own table, then removes the client
     * from every aide that has it. Idempotent: a redelivered event finds the record already there
     * and no aide with the client, and changes nothing.
     *
     * @return the number of aides changed
     */
    public int releaseClient(UUID clientId, Instant careEndedAt) {
        return tx.inTransaction(() -> {
            careEnded.lockClient(clientId);
            careEnded.recordCareEnded(clientId, careEndedAt);
            List<Aide> holders = aides.findByAssignedClient(clientId);
            int changed = 0;
            for (Aide aide : holders) {
                if (aide.releaseClient(clientId)) {
                    aides.save(aide);
                    changed++;
                }
            }
            return changed;
        });
    }

    public void deactivateAide(UUID aideId) {
        changeAide(aideId, Aide::deactivate);
    }

    public AideView getAide(UUID aideId) {
        return tx.inTransaction(() -> AideView.from(loadAide(aideId)));
    }

    // ----- nurses ----------------------------------------------------------

    public UUID hireNurse(String name, String phone, String email, UUID supervisorId) {
        return tx.inTransaction(() -> {
            Nurse nurse = Nurse.hire(name, phone, email);
            if (supervisorId != null) {
                loadNurse(supervisorId);
                nurse.reportTo(NurseId.of(supervisorId));
            }
            nurses.save(nurse);
            return nurse.id().value();
        });
    }

    public void reportTo(UUID nurseId, UUID supervisorId) {
        changeNurse(nurseId, n -> {
            loadNurse(supervisorId);
            n.reportTo(NurseId.of(supervisorId));
        });
    }

    public void setOnCall(UUID nurseId, boolean onCall) {
        changeNurse(nurseId, n -> {
            if (onCall) {
                n.goOnCall();
            } else {
                n.goOffCall();
            }
        });
    }

    public NurseView getNurse(UUID nurseId) {
        return tx.inTransaction(() -> NurseView.from(loadNurse(nurseId)));
    }

    // ----- StaffDirectory (published, read-only) -----------------------------

    @Override
    public boolean canRecordVisit(UUID aideId, UUID clientId) {
        return tx.inTransaction(() -> aides.findById(AideId.of(aideId))
                .map(a -> a.canRecordVisitFor(clientId)).orElse(false));
    }

    @Override
    public boolean nurseExists(UUID nurseId) {
        return tx.inTransaction(() -> nurses.findById(NurseId.of(nurseId)).isPresent());
    }

    @Override
    public Optional<UUID> supervisorOf(UUID nurseId) {
        return tx.inTransaction(() -> nurses.findById(NurseId.of(nurseId))
                .flatMap(Nurse::escalationTarget).map(NurseId::value));
    }

    @Override
    public Optional<UUID> anyOnCallNurse() {
        return tx.inTransaction(() -> nurses.findOnCall().stream().findFirst().map(n -> n.id().value()));
    }

    @Override
    public Optional<NurseContact> nurseContact(UUID nurseId) {
        return tx.inTransaction(() -> nurses.findById(NurseId.of(nurseId))
                .map(n -> new NurseContact(n.id().value(), n.prefersSms() ? "SMS" : "EMAIL", n.alertDestination())));
    }

    // ----- helpers ---------------------------------------------------------

    private void changeAide(UUID aideId, Consumer<Aide> action) {
        tx.inTransaction(() -> {
            Aide aide = loadAide(aideId);
            action.accept(aide);
            aides.save(aide);
        });
    }

    private void changeNurse(UUID nurseId, Consumer<Nurse> action) {
        tx.inTransaction(() -> {
            Nurse nurse = loadNurse(nurseId);
            action.accept(nurse);
            nurses.save(nurse);
        });
    }

    private Aide loadAide(UUID id) {
        return aides.findById(AideId.of(id)).orElseThrow(() -> new NotFoundException("Aide", id));
    }

    private Nurse loadNurse(UUID id) {
        return nurses.findById(NurseId.of(id)).orElseThrow(() -> new NotFoundException("Nurse", id));
    }
}
