package com.naturalist.console.architecture;

import com.naturalist.infrastructure.DomainService;
import com.naturalist.infrastructure.RestApi;
import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.lang.annotation.Annotation;
import java.lang.reflect.AnnotatedElement;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.simpleNameEndingWith;
import static com.tngtech.archunit.lang.conditions.ArchPredicates.are;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * The naturalist app's JSON API keeps to its side of the house (ADR-030 D4; slice-2 plan, "Guarding the boundary").
 * A rest-api class shares its kernel's or domain's package ({@code GraphRestController} is in
 * {@code com.naturalist.catalog}), so the rules find it by the module its class file comes from, not by package.
 * The app's own package, {@code com.naturalist.console..}, is the composition root and may reach both sides.
 */
@AnalyzeClasses(packages = "com.naturalist", importOptions = ImportOption.DoNotIncludeTests.class)
class RestApiBoundaryComplianceTest {

    /** A class file in {@code <x>-rest-api/target/classes/} or a {@code <x>-rest-api-<version>.jar}. */
    private static final Pattern REST_API_MODULE = Pattern.compile("/[a-z0-9-]+-rest-api(/target/classes/|-[^/]+\\.jar)");

    /** A class file of {@code naturalist-rest-api}, the app-wide module. */
    private static final Pattern NATURALIST_REST_API = Pattern.compile("/naturalist-rest-api(/target/classes/|-[^/]+\\.jar)");

    private static final DescribedPredicate<JavaClass> REST_API = fromModule(REST_API_MODULE, "from a *-rest-api module");

    private static final DescribedPredicate<JavaClass> NATURALIST_REST_API_CLASS =
            fromModule(NATURALIST_REST_API, "from naturalist-rest-api");

    private static final DescribedPredicate<JavaClass> DOMAIN_REST_API = REST_API.and(DescribedPredicate.not(
            NATURALIST_REST_API_CLASS)).as("from a <domain>-rest-api module");

    private static final DescribedPredicate<JavaClass> DOMAIN_CONSOLE = resideInAPackage("com.naturalist.*.console..")
            .and(DescribedPredicate.not(resideInAPackage("com.naturalist.console..")))
            .as("a domain console class");

    @ArchTest
    static final ArchRule restApiStaysOffConsoles =
            noClasses().that(REST_API)
                    .should().dependOnClassesThat(DOMAIN_CONSOLE)
                    .orShould().dependOnClassesThat().resideInAPackage("gg.jte..")
                    .because("the API answers read models, never a console's pages or templates (ADR-030 D4)");

    @ArchTest
    static final ArchRule onlyTheAppReachesTheRestApi =
            noClasses().that(DescribedPredicate.not(REST_API))
                    .and().resideOutsideOfPackage("com.naturalist.console..")
                    .should().dependOnClassesThat(REST_API)
                    .because("the dependency points one way: consoles, cores, apis and kernels never see the API");

    /** Empty until the first {@code <domain>-rest-api} arrives; the rule is armed for it. */
    @ArchTest
    static final ArchRule domainRestApisStandAlone =
            noClasses().that(DOMAIN_REST_API)
                    .should().dependOnClassesThat().resideInAPackage("com.naturalist.restapi..")
                    .orShould().dependOnClassesThat(NATURALIST_REST_API_CLASS)
                    .because("naturalist-rest-api composes the domain rest-apis, never the other way round")
                    .allowEmptyShould(true);

    @ArchTest
    static final ArchRule naturalistRestApiStaysBootable =
            noClasses().that(NATURALIST_REST_API_CLASS)
                    .should().dependOnClassesThat().resideInAPackage("com.naturalist.console..")
                    .because("adding an application class must be all it takes to deploy the API on its own");

    @ArchTest
    static final ArchRule restApiCallsPublicQueriesOnly =
            noClasses().that(REST_API)
                    .should().dependOnClassesThat(are(simpleNameEndingWith("Repository"))
                    .or(simpleNameEndingWith("RepositoryRdms"))
                    .or(simpleNameEndingWith("Dbo"))
                    .or(annotatedWith(DomainService.class)))
                    .because("a controller answers a read model from a public query or command, so no logic "
                            + "settles in the module that can see every domain (ADR-030 D4)");

    @ArchTest
    static final ArchRule onlyTheApiModuleDescribesItself =
            noClasses().that().resideOutsideOfPackage("com.naturalist.restapi..")
                    .should().dependOnClassesThat().resideInAnyPackage("org.springdoc..", "io.swagger..")
                    .because("the OpenAPI document is configured in one place (ADR-030 D5)");

    @ArchTest
    static final ArchRule apiControllersAreRestApi =
            classes().that().areAnnotatedWith(RestController.class)
                    .should(answerApiPathsOnlyAsRestApi())
                    .because("the problem shape and the boundary rules reach a controller through @RestApi");

    @ArchTest
    static final ArchRule restApiClassesComeFromRestApiModules =
            classes().that().areAnnotatedWith(RestApi.class)
                    .should(ArchCondition.from(REST_API))
                    .because("an API controller lives in a rest-api module (ADR-030 D4)");

    private static DescribedPredicate<JavaClass> fromModule(Pattern module, String description) {
        return DescribedPredicate.describe(description, javaClass -> javaClass.getSource()
                .map(source -> module.matcher(source.getUri().toString()).find())
                .orElse(false));
    }

    private static DescribedPredicate<JavaClass> annotatedWith(Class<? extends Annotation> type) {
        return DescribedPredicate.describe("annotated with @" + type.getSimpleName(),
                javaClass -> javaClass.isAnnotatedWith(type));
    }

    private static ArchCondition<JavaClass> answerApiPathsOnlyAsRestApi() {
        return new ArchCondition<>("carry @RestApi and come from a rest-api module when a mapping starts with /api/") {
            @Override
            public void check(JavaClass javaClass, ConditionEvents events) {
                Class<?> type = javaClass.reflect();
                if (paths(type).stream().noneMatch(path -> path.startsWith("/api/"))) {
                    return;
                }
                boolean holds = javaClass.isAnnotatedWith(RestApi.class) && REST_API.test(javaClass);
                events.add(new SimpleConditionEvent(javaClass, holds,
                        javaClass.getName() + " answers under /api/ but is not a @RestApi class of a rest-api module"));
            }
        };
    }

    private static List<String> paths(Class<?> type) {
        List<String> prefixes = mappingPaths(type);
        List<String> paths = new ArrayList<>();
        for (Method method : type.getDeclaredMethods()) {
            for (String path : mappingPaths(method)) {
                if (prefixes.isEmpty()) {
                    paths.add(path);
                }
                prefixes.forEach(prefix -> paths.add(prefix + path));
            }
        }
        paths.addAll(prefixes);
        return paths;
    }

    private static List<String> mappingPaths(AnnotatedElement element) {
        RequestMapping mapping = AnnotatedElementUtils.findMergedAnnotation(element, RequestMapping.class);
        if (mapping == null) {
            return List.of();
        }
        return Arrays.asList(mapping.path());
    }
}
