package com.carevoice.shared.application.port;

import java.util.function.Supplier;

/**
 * Outbound port that runs a use case inside one local transaction. Keeping it as a port means the
 * application layer stays free of Spring annotations and can be tested with plain Java.
 * <p>
 * A use case loads its aggregate, calls the domain, saves, and publishes the raised events, all
 * inside {@link #inTransaction}. A transaction never spans more than one module's tables.
 */
public interface TransactionRunner {

    <T> T inTransaction(Supplier<T> work);

    default void inTransaction(Runnable work) {
        inTransaction(() -> {
            work.run();
            return null;
        });
    }
}
