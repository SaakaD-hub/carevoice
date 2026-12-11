package com.carevoice.staff.domain.repository;

import com.carevoice.staff.domain.model.Aide;
import com.carevoice.staff.domain.valueobject.AideId;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Domain port for Aide aggregates. {@link #save} is optimistic-lock checked. */
public interface AideRepository {

    void save(Aide aide);

    Optional<Aide> findById(AideId id);

    /** Aides that currently have the client assigned. */
    List<Aide> findByAssignedClient(UUID clientId);
}
