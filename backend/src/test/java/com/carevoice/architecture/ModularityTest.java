package com.carevoice.architecture;

import com.carevoice.CareVoiceApplication;
import com.carevoice.shared.application.port.DomainEventPublisher;
import com.carevoice.shared.domain.exception.DomainException;
import com.carevoice.shared.domain.model.AggregateRoot;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModule;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.core.NamedInterface;
import org.springframework.modulith.docs.Documenter;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Spring Modulith verification: no cycles between modules, and modules only use what other
 * modules expose (their base package or explicit named interfaces such as {@code contract}).
 * Also writes the module documentation to target/spring-modulith-docs.
 */
class ModularityTest {

    private static final ApplicationModules MODULES = ApplicationModules.of(CareVoiceApplication.class);

    @Test
    @DisplayName("modules have no cycles and only use each other's published interfaces")
    void verifiesModularStructure() {
        MODULES.verify();
    }

    @Test
    @DisplayName("shared is a shared module")
    void sharedIsASharedModule() {
        assertThat(MODULES.getSharedModules())
                .extracting(m -> m.getIdentifier().toString())
                .containsExactly("shared");
    }

    @Test
    @DisplayName("the shared kernel exposes only its domain and application named interfaces")
    void sharedKernelExposesNamedInterfacesOnly() {
        ApplicationModule shared = MODULES.getModuleByName("shared").orElseThrow();

        NamedInterface domain = shared.getNamedInterfaces().getByName("domain").orElseThrow();
        NamedInterface application = shared.getNamedInterfaces().getByName("application").orElseThrow();

        assertThat(domain.contains(AggregateRoot.class)).isTrue();
        assertThat(domain.contains(DomainException.class)).isTrue();
        assertThat(application.contains(DomainEventPublisher.class)).isTrue();
        assertThat(shared.getNamedInterfaces().stream().map(NamedInterface::getName))
                .doesNotContain("adapter", "config");
    }

    @Test
    @DisplayName("client depends on no business module; staff depends only on client")
    void allowedBusinessDependencies() {
        assertThat(businessDependenciesOf("client")).isEmpty();
        assertThat(businessDependenciesOf("staff")).containsExactly("client");
    }

    @Test
    @DisplayName("business modules expose only their contract named interface")
    void businessModulesExposeContracts() {
        for (String name : new String[]{"client", "staff"}) {
            ApplicationModule module = MODULES.getModuleByName(name).orElseThrow();
            assertThat(module.getNamedInterfaces().stream().map(NamedInterface::getName))
                    .as(name).contains("contract").doesNotContain("domain", "application", "adapter", "config");
        }
    }

    private static java.util.List<String> businessDependenciesOf(String name) {
        ApplicationModule module = MODULES.getModuleByName(name).orElseThrow();
        return module.getDirectDependencies(MODULES).uniqueModules()
                .map(m -> m.getIdentifier().toString())
                .filter(id -> !id.equals("shared"))
                .distinct().sorted().toList();
    }

    @Test
    @DisplayName("module documentation is written to target/spring-modulith-docs")
    void writesDocumentation() {
        new Documenter(MODULES).writeDocumentation();
    }
}
