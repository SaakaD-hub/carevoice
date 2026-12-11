package com.carevoice.staff.domain.repository;

import com.carevoice.staff.domain.model.Nurse;
import com.carevoice.staff.domain.valueobject.NurseId;

import java.util.List;
import java.util.Optional;

/** Domain port for Nurse aggregates. {@link #save} is optimistic-lock checked. */
public interface NurseRepository {

    void save(Nurse nurse);

    Optional<Nurse> findById(NurseId id);

    List<Nurse> findOnCall();
}
