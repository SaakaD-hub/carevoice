package com.carevoice.client.adapter.out.persistence;

import com.carevoice.client.domain.model.Client;
import com.carevoice.client.domain.model.ClientStatus;
import com.carevoice.client.domain.model.FamilyContact;
import com.carevoice.client.domain.repository.ClientRepository;
import com.carevoice.client.domain.valueobject.Address;
import com.carevoice.client.domain.valueobject.ClientId;
import com.carevoice.client.domain.valueobject.ContactInfo;
import com.carevoice.client.domain.valueobject.FamilyContactId;
import com.carevoice.shared.application.exception.ConcurrentUpdateException;
import com.carevoice.shared.domain.valueobject.LanguageCode;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Persists the Client aggregate as one unit in the {@code client} schema: the client row plus
 * its family contacts. Optimistic locking: the upsert only updates when the stored version equals
 * the version the aggregate was loaded with, and then increments it; otherwise nothing changes
 * and {@link ConcurrentUpdateException} is thrown (HTTP 409).
 */
@Repository
class JdbcClientRepository implements ClientRepository {

    private final JdbcClient jdbc;

    JdbcClientRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void save(Client c) {
        int rows = jdbc.sql("""
                        INSERT INTO client.client (id, full_name, date_of_birth, preferred_language, street, city,
                                                   state, zip, status, primary_nurse_id, registered_at, version)
                        VALUES (:id, :name, :dob, :lang, :street, :city, :state, :zip, :status, :nurse, :registered, 0)
                        ON CONFLICT (id) DO UPDATE SET
                            preferred_language = EXCLUDED.preferred_language,
                            street = EXCLUDED.street, city = EXCLUDED.city, state = EXCLUDED.state, zip = EXCLUDED.zip,
                            status = EXCLUDED.status, primary_nurse_id = EXCLUDED.primary_nurse_id,
                            version = client.version + 1
                        WHERE client.version = :version
                        """)
                .param("id", c.id().value())
                .param("name", c.fullName())
                .param("dob", c.dateOfBirth())
                .param("lang", c.preferredLanguage().code())
                .param("street", c.address().street())
                .param("city", c.address().city())
                .param("state", c.address().state())
                .param("zip", c.address().zip())
                .param("status", c.status().name())
                .param("nurse", c.primaryNurseId().orElse(null))
                .param("registered", Timestamp.from(c.registeredAt()))
                .param("version", c.version())
                .update();
        if (rows == 0) {
            throw new ConcurrentUpdateException("Client", c.id());
        }

        jdbc.sql("DELETE FROM client.family_contact WHERE client_id = :id").param("id", c.id().value()).update();
        List<FamilyContact> contacts = c.contacts();
        for (int i = 0; i < contacts.size(); i++) {
            FamilyContact fc = contacts.get(i);
            jdbc.sql("""
                            INSERT INTO client.family_contact (id, client_id, name, relationship, language, phone, email,
                                                               is_primary, consented, position)
                            VALUES (:id, :client, :name, :rel, :lang, :phone, :email, :primary, :consented, :pos)
                            """)
                    .param("id", fc.id().value())
                    .param("client", c.id().value())
                    .param("name", fc.name())
                    .param("rel", fc.relationship())
                    .param("lang", fc.language().code())
                    .param("phone", fc.contactInfo().phone())
                    .param("email", fc.contactInfo().email())
                    .param("primary", fc.isPrimary())
                    .param("consented", fc.hasConsented())
                    .param("pos", i)
                    .update();
        }
    }

    @Override
    public Optional<Client> findById(ClientId id) {
        List<FamilyContact> contacts = jdbc.sql("""
                        SELECT id, name, relationship, language, phone, email, is_primary, consented
                        FROM client.family_contact WHERE client_id = :id ORDER BY position
                        """)
                .param("id", id.value())
                .query((rs, n) -> Client.restoreContact(
                        FamilyContactId.of(rs.getObject("id", UUID.class)),
                        rs.getString("name"),
                        rs.getString("relationship"),
                        LanguageCode.of(rs.getString("language")),
                        new ContactInfo(rs.getString("phone"), rs.getString("email")),
                        rs.getBoolean("is_primary"),
                        rs.getBoolean("consented")))
                .list();

        return jdbc.sql("SELECT * FROM client.client WHERE id = :id")
                .param("id", id.value())
                .query((rs, n) -> Client.restore(
                        ClientId.of(rs.getObject("id", UUID.class)),
                        rs.getString("full_name"),
                        rs.getObject("date_of_birth", LocalDate.class),
                        LanguageCode.of(rs.getString("preferred_language")),
                        new Address(rs.getString("street"), rs.getString("city"), rs.getString("state"), rs.getString("zip")),
                        ClientStatus.valueOf(rs.getString("status")),
                        rs.getObject("primary_nurse_id", UUID.class),
                        contacts,
                        rs.getTimestamp("registered_at").toInstant(),
                        rs.getInt("version")))
                .optional();
    }
}
