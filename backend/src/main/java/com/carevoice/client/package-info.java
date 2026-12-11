/**
 * Client module: people receiving home care, their address, preferred language, primary nurse,
 * family contacts and consent, and the end of care.
 * <p>
 * Public API: the {@code contract} package only ({@code ClientDirectory} queries and the
 * {@code ClientRegistered} / {@code ClientCareEnded} events). Owns the {@code client} database schema.
 * Depends on no business module.
 */
@ApplicationModule(
        displayName = "Client",
        allowedDependencies = {"shared :: domain", "shared :: application"})
package com.carevoice.client;

import org.springframework.modulith.ApplicationModule;
