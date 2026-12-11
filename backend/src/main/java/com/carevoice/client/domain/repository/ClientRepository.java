package com.carevoice.client.domain.repository;

import com.carevoice.client.domain.model.Client;
import com.carevoice.client.domain.valueobject.ClientId;

import java.util.Optional;

/**
 * Domain port: stores and loads whole Client aggregates (client + family contacts).
 * {@link #save} throws a ConcurrentUpdateException when the stored version differs from the
 * version the aggregate was loaded with.
 */
public interface ClientRepository {

    void save(Client client);

    Optional<Client> findById(ClientId id);
}
