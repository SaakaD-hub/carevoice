package com.carevoice.staff.adapter.out.persistence;

import com.carevoice.shared.application.exception.ConcurrentUpdateException;
import com.carevoice.shared.domain.valueobject.LanguageCode;
import com.carevoice.staff.domain.model.Aide;
import com.carevoice.staff.domain.model.Nurse;
import com.carevoice.staff.domain.repository.AideRepository;
import com.carevoice.staff.domain.repository.NurseRepository;
import com.carevoice.staff.domain.valueobject.AideId;
import com.carevoice.staff.domain.valueobject.NurseId;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Persists aides and nurses in the {@code staff} schema. Both aggregates are optimistic-lock
 * checked: the upsert only updates when the stored version matches, then increments it.
 * Aide languages are stored as JSONB through {@link LanguagesJson}, never by serialising the
 * domain object. {@code aide_client.client_id} is a plain UUID owned by the client module.
 */
@Repository
class JdbcStaffRepository implements AideRepository, NurseRepository {

    private static final ObjectMapper JSON = new ObjectMapper();

    /** JSON shape of the {@code staff.aide.languages} column. */
    record LanguagesJson(List<String> codes) {

        static LanguagesJson of(Set<LanguageCode> languages) {
            return new LanguagesJson(languages.stream().map(LanguageCode::code).sorted().toList());
        }

        Set<LanguageCode> toDomain() {
            return codes.stream().map(LanguageCode::of).collect(Collectors.toSet());
        }
    }

    private final JdbcClient jdbc;

    JdbcStaffRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    // ----- aides -----------------------------------------------------------

    @Override
    public void save(Aide aide) {
        int rows = jdbc.sql("""
                        INSERT INTO staff.aide (id, name, languages, active, version)
                        VALUES (:id, :name, CAST(:langs AS jsonb), :active, 0)
                        ON CONFLICT (id) DO UPDATE SET name = EXCLUDED.name, languages = EXCLUDED.languages,
                                                       active = EXCLUDED.active, version = aide.version + 1
                        WHERE aide.version = :version
                        """)
                .param("id", aide.id().value())
                .param("name", aide.name())
                .param("langs", write(LanguagesJson.of(aide.languages())))
                .param("active", aide.isActive())
                .param("version", aide.version())
                .update();
        if (rows == 0) {
            throw new ConcurrentUpdateException("Aide", aide.id());
        }
        jdbc.sql("DELETE FROM staff.aide_client WHERE aide_id = :id").param("id", aide.id().value()).update();
        for (UUID clientId : aide.assignedClients()) {
            jdbc.sql("INSERT INTO staff.aide_client (aide_id, client_id) VALUES (:aide, :client)")
                    .param("aide", aide.id().value())
                    .param("client", clientId)
                    .update();
        }
    }

    @Override
    public Optional<Aide> findById(AideId id) {
        Set<UUID> clients = new HashSet<>(jdbc.sql("SELECT client_id FROM staff.aide_client WHERE aide_id = :id")
                .param("id", id.value())
                .query((rs, n) -> rs.getObject("client_id", UUID.class))
                .list());
        return jdbc.sql("SELECT id, name, languages::text AS languages, active, version FROM staff.aide WHERE id = :id")
                .param("id", id.value())
                .query((rs, n) -> Aide.restore(
                        AideId.of(rs.getObject("id", UUID.class)),
                        rs.getString("name"),
                        read(rs.getString("languages")).toDomain(),
                        rs.getBoolean("active"),
                        clients,
                        rs.getInt("version")))
                .optional();
    }

    @Override
    public List<Aide> findByAssignedClient(UUID clientId) {
        return jdbc.sql("SELECT aide_id FROM staff.aide_client WHERE client_id = :client ORDER BY aide_id")
                .param("client", clientId)
                .query((rs, n) -> rs.getObject("aide_id", UUID.class))
                .list().stream()
                .map(aideId -> findById(AideId.of(aideId)))
                .flatMap(Optional::stream)
                .toList();
    }

    // ----- nurses ----------------------------------------------------------

    private static final RowMapper<Nurse> NURSE = (rs, n) -> {
        UUID supervisor = rs.getObject("supervisor_id", UUID.class);
        return Nurse.restore(
                NurseId.of(rs.getObject("id", UUID.class)),
                rs.getString("name"),
                rs.getString("phone"),
                rs.getString("email"),
                supervisor == null ? null : NurseId.of(supervisor),
                rs.getBoolean("on_call"),
                rs.getInt("version"));
    };

    @Override
    public void save(Nurse nurse) {
        int rows = jdbc.sql("""
                        INSERT INTO staff.nurse (id, name, phone, email, supervisor_id, on_call, version)
                        VALUES (:id, :name, :phone, :email, :supervisor, :onCall, 0)
                        ON CONFLICT (id) DO UPDATE SET name = EXCLUDED.name, phone = EXCLUDED.phone,
                            email = EXCLUDED.email, supervisor_id = EXCLUDED.supervisor_id,
                            on_call = EXCLUDED.on_call, version = nurse.version + 1
                        WHERE nurse.version = :version
                        """)
                .param("id", nurse.id().value())
                .param("name", nurse.name())
                .param("phone", nurse.phone())
                .param("email", nurse.email())
                .param("supervisor", nurse.supervisorId().map(NurseId::value).orElse(null))
                .param("onCall", nurse.isOnCall())
                .param("version", nurse.version())
                .update();
        if (rows == 0) {
            throw new ConcurrentUpdateException("Nurse", nurse.id());
        }
    }

    @Override
    public Optional<Nurse> findById(NurseId id) {
        return jdbc.sql("SELECT * FROM staff.nurse WHERE id = :id").param("id", id.value()).query(NURSE).optional();
    }

    @Override
    public List<Nurse> findOnCall() {
        return jdbc.sql("SELECT * FROM staff.nurse WHERE on_call ORDER BY name, id").query(NURSE).list();
    }

    // ----- JSON ------------------------------------------------------------

    private static String write(LanguagesJson value) {
        try {
            return JSON.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot write aide languages", e);
        }
    }

    private static LanguagesJson read(String json) {
        try {
            return JSON.readValue(json, LanguagesJson.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot read aide languages", e);
        }
    }
}
