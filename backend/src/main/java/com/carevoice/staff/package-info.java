/**
 * Staff module: home care aides (languages, client assignments) and nurses (contact for alerts,
 * supervisor chain, on-call).
 * <p>
 * Public API: the {@code contract} package only ({@code StaffDirectory}). Owns the {@code staff}
 * database schema. Uses the client module only through its contract: {@code ClientDirectory} to
 * check a client before assignment, and {@code ClientCareEnded} to release assignments.
 */
@ApplicationModule(
        displayName = "Staff",
        allowedDependencies = {"client :: contract", "shared :: domain", "shared :: application"})
package com.carevoice.staff;

import org.springframework.modulith.ApplicationModule;
