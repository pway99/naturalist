package com.naturalist.console.admin;

import com.naturalist.authority.eol.hierarchy.EolHierarchyChanged;
import com.naturalist.catalog.CatalogContribution;
import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityReferences;
import com.naturalist.events.DomainEvents;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * Renders {@code /admin/catalog} — the catalog-assembly diagnostic surface
 * described in {@code docs/plans/admin-console.md} (view 3, M1).
 *
 * <p>The contributions, providers, and domain IDs the assembled
 * {@link com.naturalist.catalog.Catalog} consumes are already Spring beans
 * fed into the {@code Catalog} {@code @Bean} by
 * {@code CatalogConfiguration}. This controller injects the same lists
 * directly — the same authoritative source the assembly itself reads —
 * rather than introducing introspection on the {@code Catalog} interface
 * that every future adapter (Solr-backed, persistent) would have to
 * implement for one caller's benefit.
 *
 * <p>No live calls into {@link CatalogContribution#searchableEntities()}
 * or {@link EntityReferences#referencesTo} are made here: a diagnostic
 * page that triggers a fan-out on every render is the wrong shape.
 * "Did my contribution get picked up?" is answered by presence in the
 * list; counts and live invocations are future enhancements.
 *
 * <p>A bean whose {@link DomainId} is missing or invalid is observed at {@code WARN}
 * ({@code catalog.domain}) and left off the page, so the rest still shows.
 */
@Controller
public class AdminCatalogController {

    private static final Observer observer = Observer.forClass(AdminCatalogController.class);

    private final List<DomainId> domains;
    private final List<CatalogContribution> contributions;
    private final List<EntityReferences<?>> providers;
    private final DomainEvents events;

    AdminCatalogController(List<DomainId> domains,
                           List<CatalogContribution> contributions,
                           List<EntityReferences<?>> providers,
                           DomainEvents events) {
        this.domains = Objects.requireNonNull(domains, "domains");
        this.contributions = Objects.requireNonNull(contributions, "contributions");
        this.providers = Objects.requireNonNull(providers, "providers");
        this.events = Objects.requireNonNull(events, "events");
    }

    /** Tells the tree of life its hierarchy changed, so it rebuilds its snapshot; for after an EOL promote or rollback. */
    @PostMapping("/admin/tree-of-life/refresh")
    String refreshTreeOfLife() {
        events.publish(EolHierarchyChanged.of());
        return "redirect:/admin/catalog?refreshed";
    }

    @GetMapping("/admin/catalog")
    String catalog(Model model, HttpServletRequest request) {
        MethodObserver methodObserver = observer.forMethod("catalog");
        Map<String, DomainGroup> bySlug = new TreeMap<>();
        for (DomainId domain : domains) {
            if (valid(methodObserver, domain)) {
                groupFor(bySlug, domain);
            }
        }
        for (CatalogContribution contribution : contributions) {
            DomainId domain = contribution.domain();
            if (valid(methodObserver, domain)) {
                groupFor(bySlug, domain).contributions.add(Bean.from(contribution.getClass()));
            }
        }
        for (EntityReferences<?> provider : providers) {
            DomainId domain = provider.domain();
            if (valid(methodObserver, domain)) {
                groupFor(bySlug, domain)
                        .providers.add(Provider.from(provider.getClass(), provider.referenceType()));
            }
        }

        List<DomainGroup> groups = new ArrayList<>(bySlug.values());
        for (DomainGroup group : groups) {
            group.contributions.sort(Comparator.comparing(Bean::fullyQualifiedName));
            group.providers.sort(Comparator
                    .comparing(Provider::referenceTypeSimpleName)
                    .thenComparing(Provider::fullyQualifiedName));
        }
        model.addAttribute("groups", groups);
        model.addAttribute("refreshed", request.getParameterMap().containsKey("refreshed"));
        CsrfToken csrf = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
        if (csrf != null) {
            model.addAttribute("_csrf", csrf);
        }
        return "admin/catalog";
    }

    /** Observes a bean's domain at {@code WARN}; an invalid one is left off the page. */
    private static boolean valid(MethodObserver methodObserver, DomainId domain) {
        return !methodObserver.state(s -> s.valueObject(domain, "domain"))
                .observe(Level.WARN)
                .isNotValid();
    }

    private static DomainGroup groupFor(Map<String, DomainGroup> bySlug, DomainId domain) {
        return bySlug.computeIfAbsent(domain.value(), DomainGroup::empty);
    }

    public static final class DomainGroup {

        private final String slug;
        private final List<Bean> contributions = new ArrayList<>();
        private final List<Provider> providers = new ArrayList<>();

        private DomainGroup(String slug) {
            this.slug = slug;
        }

        static DomainGroup empty(String slug) {
            return new DomainGroup(slug);
        }

        public String slug() {
            return slug;
        }

        public List<Bean> contributions() {
            return contributions;
        }

        public List<Provider> providers() {
            return providers;
        }
    }

    public record Bean(String simpleName, String fullyQualifiedName) {

        static Bean from(Class<?> type) {
            return new Bean(type.getSimpleName(), type.getName());
        }
    }

    public record Provider(String simpleName,
                           String fullyQualifiedName,
                           String referenceTypeSimpleName,
                           String referenceTypeFullyQualifiedName) {

        static Provider from(Class<?> type, Class<?> referenceType) {
            return new Provider(
                    type.getSimpleName(),
                    type.getName(),
                    referenceType.getSimpleName(),
                    referenceType.getName());
        }
    }
}
