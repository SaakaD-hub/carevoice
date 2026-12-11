package com.carevoice.staff.domain.model;

import com.carevoice.shared.domain.exception.DomainException;
import com.carevoice.staff.domain.valueobject.NurseId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class NurseTest {

    @Test
    @DisplayName("a nurse needs a phone or an email")
    void needsAChannel() {
        assertThatThrownBy(() -> Nurse.hire("Nina Park", null, " ")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Nurse.hire("Nina Park", "123", null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Nurse.hire("Nina Park", null, "nope")).isInstanceOf(IllegalArgumentException.class);
        assertThat(Nurse.hire("Nina Park", null, "Nina@Example.com").email()).isEqualTo("nina@example.com");
    }

    @Test
    @DisplayName("phones are normalised to 10 to 15 digits and preferred for alerts")
    void phoneNormalisedAndPreferred() {
        Nurse nurse = Nurse.hire("Nina Park", "(617) 555-0199", "nina@example.com");
        assertThat(nurse.phone()).isEqualTo("6175550199");
        assertThat(nurse.prefersSms()).isTrue();
        assertThat(nurse.alertDestination()).isEqualTo("6175550199");
    }

    @Test
    @DisplayName("a nurse cannot supervise themselves (SELF_SUPERVISION)")
    void noSelfSupervision() {
        Nurse nurse = Nurse.hire("Nina Park", "6175550199", null);
        assertThatThrownBy(() -> nurse.reportTo(nurse.id()))
                .isInstanceOf(DomainException.class)
                .satisfies(e -> assertThat(((DomainException) e).code()).isEqualTo("SELF_SUPERVISION"));
    }

    @Test
    @DisplayName("the escalation target is the supervisor; without one the nurse is the top of the chain")
    void escalationTarget() {
        Nurse nurse = Nurse.hire("Nina Park", "6175550199", null);
        assertThat(nurse.escalationTarget()).isEmpty();
        NurseId supervisor = NurseId.newId();
        nurse.reportTo(supervisor);
        assertThat(nurse.escalationTarget()).contains(supervisor);
    }

    @Test
    @DisplayName("a nurse can go on and off call")
    void onCall() {
        Nurse nurse = Nurse.hire("Nina Park", "6175550199", null);
        assertThat(nurse.isOnCall()).isFalse();
        nurse.goOnCall();
        assertThat(nurse.isOnCall()).isTrue();
        nurse.goOffCall();
        assertThat(nurse.isOnCall()).isFalse();
    }
}
