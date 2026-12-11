package com.carevoice.staff.domain.model;

import com.carevoice.shared.domain.model.AggregateRoot;
import com.carevoice.shared.domain.model.Guard;
import com.carevoice.staff.domain.valueobject.NurseId;

import java.util.Optional;
import java.util.regex.Pattern;

/**
 * A supervising nurse. Aggregate root.
 * <p>
 * Rules: a nurse needs a phone or an email so alerts can reach them; phones are normalised to
 * 10 to 15 digits; a nurse cannot supervise themselves (SELF_SUPERVISION); a nurse without a
 * supervisor is the last escalation level, after which escalation uses any on-call nurse.
 */
public final class Nurse extends AggregateRoot<NurseId> {

    private static final Pattern PHONE = Pattern.compile("^\\+?\\d{10,15}$");
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private final NurseId id;
    private final String name;
    private String phone;
    private String email;
    private NurseId supervisorId;
    private boolean onCall;
    private final int version;

    private Nurse(NurseId id, String name, String phone, String email, NurseId supervisorId, boolean onCall,
                  int version) {
        this.id = Guard.notNull(id, "id");
        this.name = Guard.maxLength(Guard.notBlank(name, "name"), 120, "name");
        setContact(phone, email);
        this.supervisorId = supervisorId;
        this.onCall = onCall;
        this.version = version;
    }

    public static Nurse hire(String name, String phone, String email) {
        return new Nurse(NurseId.newId(), name, phone, email, null, false, 0);
    }

    public static Nurse restore(NurseId id, String name, String phone, String email, NurseId supervisorId,
                                boolean onCall, int version) {
        return new Nurse(id, name, phone, email, supervisorId, onCall, version);
    }

    public void reportTo(NurseId supervisor) {
        Guard.notNull(supervisor, "supervisor");
        Guard.isTrue(!supervisor.equals(id), "SELF_SUPERVISION", "A nurse cannot supervise themselves");
        this.supervisorId = supervisor;
    }

    public void goOnCall() {
        this.onCall = true;
    }

    public void goOffCall() {
        this.onCall = false;
    }

    public void changeContact(String phone, String email) {
        setContact(phone, email);
    }

    /** Where an overdue task goes next. Empty means this nurse is the top of the chain. */
    public Optional<NurseId> escalationTarget() {
        return Optional.ofNullable(supervisorId);
    }

    public boolean prefersSms() {
        return phone != null;
    }

    public String alertDestination() {
        return phone != null ? phone : email;
    }

    private void setContact(String phone, String email) {
        String p = phone == null || phone.isBlank() ? null : normalisePhone(phone);
        String e = email == null || email.isBlank() ? null : email.strip().toLowerCase();
        if (p == null && e == null) {
            throw new IllegalArgumentException("a nurse needs a phone or an email for alerts");
        }
        if (p != null && !PHONE.matcher(p).matches()) {
            throw new IllegalArgumentException("phone must have 10 to 15 digits");
        }
        if (e != null && !EMAIL.matcher(e).matches()) {
            throw new IllegalArgumentException("email address is not valid");
        }
        this.phone = p;
        this.email = e;
    }

    private static String normalisePhone(String raw) {
        String trimmed = raw.strip();
        String digits = trimmed.replaceAll("[^0-9]", "");
        return trimmed.startsWith("+") ? "+" + digits : digits;
    }

    @Override
    public NurseId id() {
        return id;
    }

    public String name() {
        return name;
    }

    public String phone() {
        return phone;
    }

    public String email() {
        return email;
    }

    public Optional<NurseId> supervisorId() {
        return Optional.ofNullable(supervisorId);
    }

    public boolean isOnCall() {
        return onCall;
    }

    public int version() {
        return version;
    }
}
