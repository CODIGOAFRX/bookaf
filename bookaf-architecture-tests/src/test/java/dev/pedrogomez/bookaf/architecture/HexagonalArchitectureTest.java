package dev.pedrogomez.bookaf.architecture;

import com.tngtech.archunit.core.importer.ImportOption.DoNotIncludeTests;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.CompositeArchRule;

import java.util.ArrayList;
import java.util.List;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/** Reglas de la arquitectura hexagonal de BookAF (docs/arquitectura.md §1 y CLAUDE.md). */
@AnalyzeClasses(packages = "dev.pedrogomez.bookaf", importOptions = DoNotIncludeTests.class)
class HexagonalArchitectureTest {

    private static final String ROOT = "dev.pedrogomez.bookaf";
    private static final String DOMAIN = ROOT + ".domain..";
    private static final String APPLICATION = ROOT + ".application..";
    private static final String BOOTSTRAP = ROOT + ".bootstrap..";
    private static final String ADAPTERS = ROOT + ".adapter..";

    private static final String[] FRAMEWORKS = {
            "org.springframework..", "jakarta..", "javax.persistence..", "com.fasterxml.jackson..",
            "tools.jackson..", "lombok.."};

    private static final List<String> ADAPTER_PACKAGES = List.of(
            ROOT + ".adapter.in.rest..", ROOT + ".adapter.in.ws..", ROOT + ".adapter.in.cli..",
            ROOT + ".adapter.out.memory..", ROOT + ".adapter.out.jpa..", ROOT + ".adapter.out.marketsim..",
            ROOT + ".adapter.out.outbox..");

    // ---------- Dominio ----------

    @ArchTest
    static final ArchRule dominioSinFrameworks = noClasses().that().resideInAPackage(DOMAIN)
            .should().dependOnClassesThat().resideInAnyPackage(FRAMEWORKS)
            .because("bookaf-domain no tiene dependencias de producción");

    @ArchTest
    static final ArchRule dominioNoConoceCapasExteriores = noClasses().that().resideInAPackage(DOMAIN)
            .should().dependOnClassesThat().resideInAnyPackage(APPLICATION, ADAPTERS, BOOTSTRAP);

    @ArchTest
    static final ArchRule dominioSoloDependeDelJdkYDeSiMismo = classes().that().resideInAPackage(DOMAIN)
            .should().onlyDependOnClassesThat().resideInAnyPackage(DOMAIN, "java..")
            .because("el dominio es Java puro");

    // ---------- Aplicación ----------

    @ArchTest
    static final ArchRule aplicacionSinFrameworks = noClasses().that().resideInAPackage(APPLICATION)
            .should().dependOnClassesThat().resideInAnyPackage(FRAMEWORKS);

    @ArchTest
    static final ArchRule aplicacionNoConoceAdaptadoresNiBootstrap = noClasses().that().resideInAPackage(APPLICATION)
            .should().dependOnClassesThat().resideInAnyPackage(ADAPTERS, BOOTSTRAP);

    @ArchTest
    static final ArchRule aplicacionSoloDependeDelDominioYDelJdk = classes().that().resideInAPackage(APPLICATION)
            .should().onlyDependOnClassesThat().resideInAnyPackage(APPLICATION, DOMAIN, "java..");

    // ---------- Adaptadores ----------

    @ArchTest
    static final ArchRule adaptadoresNoDependenEntreSi = adaptadoresIndependientes();

    @ArchTest
    static final ArchRule adaptadoresNoDependenDeBootstrap = noClasses().that().resideInAPackage(ADAPTERS)
            .should().dependOnClassesThat().resideInAPackage(BOOTSTRAP)
            .allowEmptyShould(true);

    private static ArchRule adaptadoresIndependientes() {
        List<ArchRule> rules = new ArrayList<>();
        for (String adapter : ADAPTER_PACKAGES) {
            String[] others = ADAPTER_PACKAGES.stream().filter(p -> !p.equals(adapter)).toArray(String[]::new);
            rules.add(noClasses().that().resideInAPackage(adapter)
                    .should().dependOnClassesThat().resideInAnyPackage(others)
                    .because("cada adaptador solo depende de sí mismo, application, domain y librerías")
                    .allowEmptyShould(true));
        }
        CompositeArchRule composite = CompositeArchRule.of(rules.getFirst());
        for (ArchRule rule : rules.subList(1, rules.size())) {
            composite = composite.and(rule);
        }
        return composite.allowEmptyShould(true);
    }
}
