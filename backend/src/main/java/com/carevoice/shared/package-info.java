/**
 * Shared kernel: the few building blocks every business module needs (aggregate base class,
 * domain event and exception types, argument guards, supported languages, and the ports for
 * publishing events and running transactions).
 * <p>
 * Declared as a shared module on {@code CareVoiceApplication}. The module is CLOSED: other modules
 * may only use the packages exposed as the named interfaces {@code domain} and {@code application}.
 * Adapters and configuration in this module are internal.
 * <p>
 * Keep it small. Business concepts belong to the module that owns them; something moves here only
 * when several modules genuinely share it and it has no single owner. This module depends on no
 * business module.
 */
@ApplicationModule(displayName = "Shared Kernel")
package com.carevoice.shared;

import org.springframework.modulith.ApplicationModule;
