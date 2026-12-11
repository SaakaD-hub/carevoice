package com.carevoice.staff.domain.model;

import com.carevoice.shared.domain.exception.DomainException;
import com.carevoice.shared.domain.valueobject.LanguageCode;
import com.carevoice.staff.domain.valueobject.AssignableClient;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AideTest {

    private final UUID clientId = UUID.randomUUID();
    private final Aide aide = Aide.hire("Rosa Diaz", Set.of(LanguageCode.ENGLISH, LanguageCode.of("es")));

    private static String code(Throwable t) {
        return ((DomainException) t).code();
    }

    @Test
    @DisplayName("an aide is hired active with a name and the languages spoken")
    void hire() {
        assertThat(aide.isActive()).isTrue();
        assertThat(aide.languages()).containsExactlyInAnyOrder(LanguageCode.ENGLISH, LanguageCode.of("es"));
        assertThat(aide.assignedClients()).isEmpty();
        assertThatThrownBy(() -> Aide.hire("No Languages", Set.of())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Aide.hire(" ", Set.of(LanguageCode.ENGLISH))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("an active aide can be assigned an active client and may then record visits for it")
    void assign() {
        aide.assignClient(new AssignableClient(clientId, true));
        assertThat(aide.assignedClients()).containsExactly(clientId);
        assertThat(aide.canRecordVisitFor(clientId)).isTrue();
        assertThat(aide.canRecordVisitFor(UUID.randomUUID())).isFalse();
    }

    @Test
    @DisplayName("a client whose care ended cannot be assigned (CLIENT_NOT_ACTIVE)")
    void inactiveClient() {
        assertThatThrownBy(() -> aide.assignClient(new AssignableClient(clientId, false)))
                .isInstanceOf(DomainException.class)
                .satisfies(e -> assertThat(code(e)).isEqualTo("CLIENT_NOT_ACTIVE"));
        assertThat(aide.assignedClients()).isEmpty();
    }

    @Test
    @DisplayName("an inactive aide cannot be assigned clients (AIDE_INACTIVE)")
    void inactiveAide() {
        aide.deactivate();
        assertThatThrownBy(() -> aide.assignClient(new AssignableClient(clientId, true)))
                .isInstanceOf(DomainException.class)
                .satisfies(e -> assertThat(code(e)).isEqualTo("AIDE_INACTIVE"));
    }

    @Test
    @DisplayName("deactivating an aide clears their assignments and stops visit recording")
    void deactivateClears() {
        aide.assignClient(new AssignableClient(clientId, true));
        aide.deactivate();
        assertThat(aide.isActive()).isFalse();
        assertThat(aide.assignedClients()).isEmpty();
        assertThat(aide.canRecordVisitFor(clientId)).isFalse();
    }

    @Test
    @DisplayName("releasing a client is idempotent")
    void releaseIsIdempotent() {
        aide.assignClient(new AssignableClient(clientId, true));
        assertThat(aide.releaseClient(clientId)).isTrue();
        assertThat(aide.releaseClient(clientId)).isFalse();
        assertThat(aide.assignedClients()).isEmpty();
    }
}
