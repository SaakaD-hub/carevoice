package com.carevoice.architecture;

import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideOutsideOfPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

/**
 * Clean/Hexagonal layer rules, checked on production classes. These complement
 * {@link ModularityTest}: Spring Modulith guards the boundaries between modules, ArchUnit guards
 * the layers inside each module.
 * <p>
 * The only framework code allowed in domain, application and contract packages is Spring Modulith
 * metadata ({@code @NamedInterface}, {@code @ApplicationModule}) in {@code package-info.java}.
 */
@AnalyzeClasses(packages = "com.carevoice", importOptions = ImportOption.DoNotIncludeTests.class)
class LayerRulesTest {

    private static final String[] INNER_LAYERS = {"..domain..", "..application..", "..contract.."};
    private static final String[] FRAMEWORKS = {
            "org.springframework..", "jakarta..", "javax.persistence..", "com.fasterxml..", "org.hibernate.."};

    /** Packages that are not business modules and never hold domain code. */
    private static final Set<String> NON_MODULES = Set.of("shared", "health");
    private static final Pattern MODULE = Pattern.compile("^com\\.carevoice\\.([a-z]+)(\\.([a-z]+))?.*");

    @ArchTest
    static final ArchRule innerLayersAreFrameworkFree = noClasses()
            .that().resideInAnyPackage(INNER_LAYERS)
            .and().doNotHaveSimpleName("package-info")
            .should().dependOnClassesThat().resideInAnyPackage(FRAMEWORKS)
            .as("domain, application and contract classes do not use Spring, Jakarta, JPA or Jackson");

    @ArchTest
    static final ArchRule domainDoesNotReadTheSystemClock = noClasses()
            .that().resideInAPackage("..domain..")
            .should().callMethod(Instant.class, "now")
            .orShould().callMethod(LocalDate.class, "now")
            .orShould().callMethod(LocalDateTime.class, "now")
            .orShould().callMethod(OffsetDateTime.class, "now")
            .orShould().callMethod(ZonedDateTime.class, "now")
            .orShould().callMethod(Clock.class, "systemUTC")
            .orShould().callMethod(Clock.class, "systemDefaultZone")
            .orShould().callMethod(System.class, "currentTimeMillis")
            .as("domain code takes time from an injected Clock, never from the system clock");

    @ArchTest
    static final ArchRule domainDoesNotDependOnOuterLayers = noClasses()
            .that().resideInAPackage("..domain..")
            .should().dependOnClassesThat().resideInAnyPackage("..application..", "..adapter..", "..config..")
            .allowEmptyShould(true)
            .as("the domain layer depends on nothing outside the domain");

    @ArchTest
    static final ArchRule applicationDoesNotDependOnAdapters = noClasses()
            .that().resideInAPackage("..application..")
            .should().dependOnClassesThat().resideInAnyPackage("..adapter..", "..config..")
            .allowEmptyShould(true)
            .as("application services reach adapters only through ports");

    @ArchTest
    static final ArchRule sharedKernelDependsOnNoModule = noClasses()
            .that().resideInAPackage("com.carevoice.shared..")
            .should().dependOnClassesThat(resideInAPackage("com.carevoice..")
                    .and(resideOutsideOfPackage("com.carevoice.shared..")))
            .as("the shared kernel depends on no business module");

    @ArchTest
    static final ArchRule modulesUseOnlyContractsOfOtherModules = classes()
            .that().resideInAPackage("com.carevoice..")
            .should(useOtherModulesOnlyThroughPublicApi())
            .as("modules use other modules only through their contract package and the shared kernel's domain/application packages");

    @ArchTest
    static final ArchRule modulesAreFreeOfCycles = slices()
            .matching("com.carevoice.(*)..")
            .should().beFreeOfCycles()
            .as("there are no dependency cycles between modules");

    /**
     * Rejects any dependency on another module's domain, application, adapter or config classes
     * (which covers repositories and persistence implementations). Allowed targets: the same
     * module, another module's {@code contract} package, and the shared kernel's {@code domain}
     * and {@code application} packages.
     */
    private static ArchCondition<JavaClass> useOtherModulesOnlyThroughPublicApi() {
        return new ArchCondition<>("use other modules only through their public API") {
            @Override
            public void check(JavaClass source, ConditionEvents events) {
                Optional<String> sourceModule = moduleOf(source.getPackageName());
                if (sourceModule.isEmpty()) {
                    return;
                }
                for (Dependency dependency : source.getDirectDependenciesFromSelf()) {
                    String targetPackage = dependency.getTargetClass().getPackageName();
                    Matcher target = MODULE.matcher(targetPackage);
                    if (!target.matches() || target.group(1).equals(sourceModule.get())) {
                        continue;
                    }
                    String targetModule = target.group(1);
                    String targetLayer = target.group(3);
                    boolean allowed = targetModule.equals("shared")
                            ? "domain".equals(targetLayer) || "application".equals(targetLayer)
                            : !NON_MODULES.contains(targetModule) && "contract".equals(targetLayer);
                    if (!allowed) {
                        events.add(SimpleConditionEvent.violated(dependency, dependency.getDescription()));
                    }
                }
            }
        };
    }

    private static Optional<String> moduleOf(String packageName) {
        Matcher m = MODULE.matcher(packageName);
        return m.matches() ? Optional.of(m.group(1)) : Optional.empty();
    }
}
