package com.naturalist.catalog.inmem;

import com.naturalist.catalog.Catalog;
import com.naturalist.catalog.CatalogContribution;
import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.catalog.EntityReferences;
import com.naturalist.catalog.MatchKind;
import com.naturalist.catalog.SearchHit;
import com.naturalist.catalog.SearchMisses;
import com.naturalist.catalog.SearchResults;
import com.naturalist.catalog.CatalogContribution.SearchEntry;
import com.naturalist.chemistry.TestChemistryIdentifiers.Compounds;
import com.naturalist.chemistry.compound.CompoundName;
import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.insects.InsectSpeciesName;
import com.naturalist.insects.TestInsectsIdentifiers.InsectSpecies;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.Observer;
import com.naturalist.test.observability.ObserverCounts;
import com.naturalist.plants.PlantSpeciesName;
import com.naturalist.plants.TestPlantsIdentifiers;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InMemoryCatalogTest {

    // Test-local DomainId records — the kernel test stays decoupled from the
    // production per-domain api modules (plants-api, chemistry-api,
    // insects-api). The slug values match production for readability of
    // assertions but the types are deliberately distinct.
    private record Plants() implements DomainId {
        @Override
        public String value() {
            return "plants";
        }
    }

    private record Chemistry() implements DomainId {
        @Override
        public String value() {
            return "chemistry";
        }
    }

    private record Insects() implements DomainId {
        @Override
        public String value() {
            return "insects";
        }
    }

    private static final EntityRef CALIFORNIA_PIPEVINE = new EntityRef(
            new Plants(), TestPlantsIdentifiers.Plants.CaliforniaPipevine.name);
    private static final EntityRef BORAGE = new EntityRef(
            new Plants(), TestPlantsIdentifiers.Plants.Borage.name);
    private static final EntityRef CRIMSON_CLOVER = new EntityRef(
            new Plants(), PlantSpeciesName.of("crimson-clover"));
    private static final EntityRef WHITE_CLOVER = new EntityRef(
            new Plants(), PlantSpeciesName.of("white-clover"));
    private static final EntityRef THYMOL = new EntityRef(
            new Chemistry(), Compounds.Thymol.name);
    private static final EntityRef BATTUS_PHILENOR = new EntityRef(
            new Insects(), InsectSpecies.BattusPhilenor.name);

    private static final CompoundName THYMOL_NAME = Compounds.Thymol.name;
    private static final CompoundName UNKNOWN_COMPOUND = Compounds.NotFound.name;

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    private static CatalogContribution contribution(DomainId domain, SearchEntry... entities) {
        return new CatalogContribution() {
            @Override
            public DomainId domain() {
                return domain;
            }

            @Override
            public Stream<SearchEntry> searchEntries() {
                return Stream.of(entities);
            }
        };
    }

    private static SearchEntry entity(EntityRef target, String... tokens) {
        return new SearchEntry(target, Stream.of(tokens));
    }

    private static <T extends EntityName> EntityReferences<T> provider(
            DomainId domain, Class<T> referenceType, Map<T, List<EntityRef>> table) {
        return new EntityReferences<T>() {
            @Override
            public DomainId domain() {
                return domain;
            }

            @Override
            public Class<T> referenceType() {
                return referenceType;
            }

            @Override
            public Stream<EntityRef> referencesTo(T target) {
                return table.getOrDefault(target, List.of()).stream();
            }
        };
    }

    private static <T extends EntityName> EntityReferences<T> throwingProvider(
            DomainId domain, Class<T> referenceType) {
        return new EntityReferences<T>() {
            @Override
            public DomainId domain() {
                return domain;
            }

            @Override
            public Class<T> referenceType() {
                return referenceType;
            }

            @Override
            public Stream<EntityRef> referencesTo(T target) {
                throw new RuntimeException("simulated provider failure");
            }
        };
    }

    // -----------------------------------------------------------------
    // Search direction
    // -----------------------------------------------------------------

    @Test
    void exactSlugMatchYieldsExactSlugHit() {
        Catalog catalog = CatalogAssembly.from(contribution(new Plants(),
                entity(CALIFORNIA_PIPEVINE, "Aristolochia californica")));

        SearchResults results = catalog.search("aristolochia-californica");

        assertThat(results.stream()).hasSize(1);
        SearchHit hit = results.stream().findFirst().orElseThrow();
        assertThat(hit.target()).isEqualTo(CALIFORNIA_PIPEVINE);
        assertThat(hit.kind()).isEqualTo(MatchKind.EXACT_SLUG);
    }

    @Test
    void exactTokenMatchYieldsExactTokenHit() {
        Catalog catalog = CatalogAssembly.from(contribution(new Plants(),
                entity(CALIFORNIA_PIPEVINE, "Aristolochia californica", "Aristolochia")));

        SearchResults results = catalog.search("aristolochia");

        assertThat(results.stream())
                .extracting(SearchHit::kind)
                .containsExactly(MatchKind.EXACT_TOKEN);
        assertThat(results.stream().findFirst().orElseThrow().target())
                .isEqualTo(CALIFORNIA_PIPEVINE);
    }

    @Test
    void genusLevelAmbiguityReturnsAllMatches() {
        Catalog catalog = CatalogAssembly.from(contribution(new Plants(),
                entity(CRIMSON_CLOVER, "Trifolium pratense", "Trifolium"),
                entity(WHITE_CLOVER, "Trifolium repens", "Trifolium")));

        SearchResults results = catalog.search("trifolium");

        assertThat(results.stream())
                .extracting(SearchHit::target)
                .containsExactlyInAnyOrder(CRIMSON_CLOVER, WHITE_CLOVER);
        assertThat(results.stream())
                .extracting(SearchHit::kind)
                .containsOnly(MatchKind.EXACT_TOKEN);
    }

    @Test
    void searchIsCaseInsensitive() {
        Catalog catalog = CatalogAssembly.from(contribution(new Plants(),
                entity(CALIFORNIA_PIPEVINE, "Aristolochia californica")));

        SearchResults lower = catalog.search("aristolochia");
        SearchResults upper = catalog.search("ARISTOLOCHIA");
        SearchResults mixed = catalog.search("ArIstOlOchIa");

        assertThat(lower.stream()).hasSize(1);
        assertThat(upper.stream()).hasSize(1);
        assertThat(mixed.stream()).hasSize(1);
        assertThat(lower.stream().findFirst().orElseThrow().target())
                .isEqualTo(CALIFORNIA_PIPEVINE);
    }

    @Test
    void prefixMatchYieldsPrefixHit() {
        Catalog catalog = CatalogAssembly.from(contribution(new Plants(),
                entity(CALIFORNIA_PIPEVINE, "Aristolochia californica")));

        SearchResults results = catalog.search("arist");

        assertThat(results.stream())
                .extracting(SearchHit::kind)
                .containsOnly(MatchKind.PREFIX);
        assertThat(results.stream())
                .extracting(SearchHit::target)
                .containsExactly(CALIFORNIA_PIPEVINE);
    }

    @Test
    void exactMatchPreferredOverPrefix() {
        // The query exact-matches Borage's slug. Indexed tokens that begin
        // with the same prefix ("borago", "borago officinalis") would
        // prefix-match through the per-token loop, but the whole-input
        // slug fast-path resolves the slug-shaped query directly to
        // EXACT_SLUG regardless of any longer indexed tokens.
        Catalog catalog = CatalogAssembly.from(contribution(new Plants(),
                entity(BORAGE, "borago", "borago officinalis")));

        SearchResults results = catalog.search("borago-officinalis");

        SearchHit hit = results.stream().findFirst().orElseThrow();
        assertThat(hit.kind()).isEqualTo(MatchKind.EXACT_SLUG);
    }

    @Test
    void abbreviatedBinomialResolvesIndependentlyOfFullForm() {
        // "A. californica" tokenises to "a" + "californica"; both individually
        // index against the same target, so the search resolves the entity
        // through either token's exact-match path.
        Catalog catalog = CatalogAssembly.from(contribution(new Plants(),
                entity(CALIFORNIA_PIPEVINE, "A. californica")));

        SearchResults results = catalog.search("californica");

        assertThat(results.stream())
                .extracting(SearchHit::target)
                .containsExactly(CALIFORNIA_PIPEVINE);
    }

    @Test
    void hitsOrderedByKindThenSlug() {
        // Two entities matched at different kinds; the EXACT_SLUG hit must
        // sort ahead of the EXACT_TOKEN hit regardless of how the slugs
        // compare alphabetically. THYMOL's single-token slug ("thymol")
        // exact-matches under the per-token path; binomial slugs don't —
        // they're hyphenated and only resolve through the whole-input
        // slug fast-path.
        Catalog catalog = CatalogAssembly.from(
                contribution(new Chemistry(),
                        entity(THYMOL, "thymol", "shared")),
                contribution(new Plants(),
                        entity(CALIFORNIA_PIPEVINE, "shared")));

        SearchResults results = catalog.search("shared thymol");

        // THYMOL: EXACT_SLUG via "thymol"; CALIFORNIA_PIPEVINE: only
        // EXACT_TOKEN via "shared". THYMOL must come first.
        assertThat(results.stream())
                .extracting(SearchHit::target)
                .containsExactly(THYMOL, CALIFORNIA_PIPEVINE);
    }

    @Test
    void emptyInputReturnsEmptyResults() {
        Catalog catalog = CatalogAssembly.from(contribution(new Plants(),
                entity(BORAGE, "borage")));

        assertThat(catalog.search("").stream()).isEmpty();
        assertThat(catalog.search("   ").stream()).isEmpty();
    }

    @Test
    void nullInputReturnsEmptyResults() {
        Catalog catalog = CatalogAssembly.from(contribution(new Plants(),
                entity(BORAGE, "borage")));

        assertThat(catalog.search(null).stream()).isEmpty();
    }

    /** A null text is a caller's mistake, counted at {@code WARN}; a blank one is an empty search, not counted. */
    @Test
    void nullInputIsCountedAndBlankIsNot() {
        Catalog catalog = CatalogAssembly.from(contribution(new Plants(),
                entity(BORAGE, "borage")));
        SearchResults nullText = catalog.search(null);
        SearchResults blankText = catalog.search("   ");

        assertThat(nullText.stream()).isEmpty();
        assertThat(blankText.stream()).isEmpty();
        assertThat(counts.violations("InMemoryCatalog.search.text"))
                .as("null text count, blank uncounted")
                .filteredOn(r -> "argument".equals(r.kind()) && "warn".equals(r.level()))
                .hasSize(1);
    }

    @Test
    void unknownTokenReturnsEmptyResults() {
        Catalog catalog = CatalogAssembly.from(contribution(new Plants(),
                entity(BORAGE, "borage")));

        SearchResults results = catalog.search("zzz-no-such-thing");

        assertThat(results.stream()).isEmpty();
    }

    @Test
    void aMissIsCountedUnderItsNormalizedQueryAndAHitIsNot() {
        Catalog catalog = CatalogAssembly.from(contribution(new Plants(),
                entity(BORAGE, "borage")));
        catalog.search("  Wollemi Pine ");
        catalog.search("borage");

        assertThat(counts.counted(SearchMisses.METER))
                .filteredOn(r -> "wollemi pine".equals(r.tag("query")))
                .hasSize(1);
        assertThat(counts.counted(SearchMisses.METER))
                .filteredOn(r -> "borage".equals(r.tag("query")))
                .isEmpty();
    }

    @Test
    void emptyContributionListYieldsEmptyCatalog() {
        Catalog catalog = CatalogAssembly.from(List.of());

        assertThat(catalog.search("anything").stream()).isEmpty();
    }

    @Test
    void contributionWithNoEntitiesIsLegal() {
        Catalog catalog = CatalogAssembly.from(contribution(new Plants()));

        assertThat(catalog.search("anything").stream()).isEmpty();
    }

    @Test
    void multipleContributionsCompose() {
        Catalog catalog = CatalogAssembly.from(
                contribution(new Plants(),
                        entity(CALIFORNIA_PIPEVINE, "Aristolochia californica")),
                contribution(new Chemistry(),
                        entity(THYMOL, "thymol")));

        assertThat(catalog.search("aristolochia").stream())
                .extracting(SearchHit::target)
                .containsExactly(CALIFORNIA_PIPEVINE);
        assertThat(catalog.search("thymol").stream())
                .extracting(SearchHit::target)
                .containsExactly(THYMOL);
    }

    @Test
    void searchEntryInvariantsRejectNullTarget() {
        Observer observer = Observer.forClass(InMemoryCatalogTest.class);
        SearchEntry entity = new SearchEntry(null, Stream.empty());

        InvariantObservation result = observer.forMethod("searchEntryInvariantsRejectNullTarget")
                .observable(entity, "entity");

        assertThat(result.violationNames())
                .anyMatch(n -> n.contains(".target"));
    }

    @Test
    void searchEntryInvariantsRejectNullTokenStream() {
        Observer observer = Observer.forClass(InMemoryCatalogTest.class);
        SearchEntry entity = new SearchEntry(BORAGE, null);

        InvariantObservation result = observer.forMethod("searchEntryInvariantsRejectNullTokenStream")
                .observable(entity, "entity");

        assertThat(result.violationNames())
                .anyMatch(n -> n.endsWith(".tokens"));
    }

    @Test
    void groupedByDomainPreservesWithinDomainOrdering() {
        // Two Plants entities matched at the same kind (EXACT_TOKEN via
        // "shared") sort alphabetically by slug within their domain group.
        // CALIFORNIA_PIPEVINE's slug `aristolochia-californica` sorts
        // before BORAGE's `borago-officinalis`.
        Catalog catalog = CatalogAssembly.from(
                contribution(new Plants(),
                        entity(BORAGE, "shared"),
                        entity(CALIFORNIA_PIPEVINE, "shared")),
                contribution(new Chemistry(),
                        entity(THYMOL, "shared")));

        SearchResults results = catalog.search("shared");
        Map<DomainId, List<SearchHit>> grouped = results.groupedByDomain();

        assertThat(grouped.keySet()).contains(new Plants(), new Chemistry());
        assertThat(grouped.get(new Plants()))
                .extracting(SearchHit::target)
                .containsExactly(CALIFORNIA_PIPEVINE, BORAGE);
    }

    // -----------------------------------------------------------------
    // Exact slug resolution (findBySlug)
    // -----------------------------------------------------------------

    @Test
    void findBySlugResolvesCanonicalSlugToItsRef() {
        Catalog catalog = CatalogAssembly.from(contribution(new Plants(),
                entity(BORAGE, "borago officinalis")));

        assertThat(catalog.findBySlug(NamedValues.value(BORAGE.name()))).contains(BORAGE);
    }

    @Test
    void findBySlugIsCaseInsensitiveAndTrimmed() {
        Catalog catalog = CatalogAssembly.from(contribution(new Plants(),
                entity(BORAGE, "borage")));

        assertThat(catalog.findBySlug(NamedValues.value(BORAGE.name()).toUpperCase())).contains(BORAGE);
        assertThat(catalog.findBySlug("  " + NamedValues.value(BORAGE.name()) + "  ")).contains(BORAGE);
    }

    @Test
    void findBySlugMissReturnsEmpty() {
        Catalog catalog = CatalogAssembly.from(contribution(new Plants(),
                entity(BORAGE, "borage")));

        assertThat(catalog.findBySlug("no-such-slug")).isEmpty();
    }

    @Test
    void findBySlugNullOrBlankReturnsEmpty() {
        Catalog catalog = CatalogAssembly.from(contribution(new Plants(),
                entity(BORAGE, "borage")));

        assertThat(catalog.findBySlug(null)).isEmpty();
        assertThat(catalog.findBySlug("")).isEmpty();
        assertThat(catalog.findBySlug("   ")).isEmpty();
    }

    @Test
    void findBySlugMatchesCanonicalSlugNotACoincidentalToken() {
        // BORAGE indexes THYMOL's slug ("thymol") as a mere search token;
        // THYMOL is the entity whose *canonical slug* is "thymol".
        // findBySlug resolves to the slug owner, never the token holder.
        Catalog catalog = CatalogAssembly.from(
                contribution(new Chemistry(), entity(THYMOL, "extra")),
                contribution(new Plants(), entity(BORAGE, NamedValues.value(THYMOL.name()))));

        assertThat(catalog.findBySlug(NamedValues.value(THYMOL.name()))).contains(THYMOL);
    }

    // -----------------------------------------------------------------
    // Inverse direction (unchanged from M3)
    // -----------------------------------------------------------------

    @Test
    void domainsReferencingReturnsDomainsWithMatchingProviders() {
        EntityReferences<CompoundName> plantsRefs = provider(new Plants(),
                CompoundName.class, Map.of());
        EntityReferences<CompoundName> insectsRefs = provider(new Insects(),
                CompoundName.class, Map.of());
        Catalog catalog = CatalogAssembly.from(List.of(), List.of(plantsRefs, insectsRefs));

        assertThat(catalog.domainsReferencing(CompoundName.class))
                .containsExactlyInAnyOrder(new Plants(), new Insects());
    }

    @Test
    void domainsReferencingReturnsEmptyForUnknownType() {
        EntityReferences<CompoundName> plantsRefs = provider(new Plants(),
                CompoundName.class, Map.of());
        Catalog catalog = CatalogAssembly.from(List.of(), List.of(plantsRefs));

        assertThat(catalog.domainsReferencing(InsectSpeciesName.class)).isEmpty();
    }

    @Test
    void domainsReferencingReturnsEmptyForNullType() {
        Catalog catalog = CatalogAssembly.from(List.of(), List.of());

        assertThat(catalog.domainsReferencing(null)).isEmpty();
    }

    @Test
    void findReferencesToGroupsByDomain() {
        EntityReferences<CompoundName> plantsRefs = provider(new Plants(),
                CompoundName.class,
                Map.of(THYMOL_NAME, List.of(CALIFORNIA_PIPEVINE)));
        EntityReferences<CompoundName> insectsRefs = provider(new Insects(),
                CompoundName.class,
                Map.of(THYMOL_NAME, List.of(BATTUS_PHILENOR)));
        Catalog catalog = CatalogAssembly.from(List.of(), List.of(plantsRefs, insectsRefs));

        Map<DomainId, List<EntityRef>> result = catalog.findReferencesTo(THYMOL_NAME);

        assertThat(result).containsOnlyKeys(new Plants(), new Insects());
        assertThat(result.get(new Plants())).containsExactly(CALIFORNIA_PIPEVINE);
        assertThat(result.get(new Insects())).containsExactly(BATTUS_PHILENOR);
    }

    @Test
    void findReferencesToReturnsEmptyMapForUnknownTarget() {
        EntityReferences<CompoundName> plantsRefs = provider(new Plants(),
                CompoundName.class,
                Map.of(THYMOL_NAME, List.of(CALIFORNIA_PIPEVINE)));
        Catalog catalog = CatalogAssembly.from(List.of(), List.of(plantsRefs));

        Map<DomainId, List<EntityRef>> result = catalog.findReferencesTo(UNKNOWN_COMPOUND);

        assertThat(result).isNotNull().isEmpty();
    }

    @Test
    void findReferencesToReturnsEmptyMapForNullTarget() {
        Catalog catalog = CatalogAssembly.from(List.of(), List.of());

        assertThat(catalog.findReferencesTo(null)).isNotNull().isEmpty();
    }

    @Test
    void findReferencesToSurvivesAThrowingProvider() {
        EntityReferences<CompoundName> plantsRefs = throwingProvider(
                new Plants(), CompoundName.class);
        EntityReferences<CompoundName> insectsRefs = provider(new Insects(),
                CompoundName.class,
                Map.of(THYMOL_NAME, List.of(BATTUS_PHILENOR)));
        Catalog catalog = CatalogAssembly.from(List.of(), List.of(plantsRefs, insectsRefs));

        Map<DomainId, List<EntityRef>> result = catalog.findReferencesTo(THYMOL_NAME);

        assertThat(result).containsOnlyKeys(new Insects());
        assertThat(result.get(new Insects())).containsExactly(BATTUS_PHILENOR);
    }

    @Test
    void domainsReferencingResultIsImmutable() {
        EntityReferences<CompoundName> plantsRefs = provider(new Plants(),
                CompoundName.class, Map.of());
        Catalog catalog = CatalogAssembly.from(List.of(), List.of(plantsRefs));

        Set<DomainId> result = catalog.domainsReferencing(CompoundName.class);

        assertThatThrownBy(() -> result.add(new Insects()))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void findReferencesToResultIsImmutable() {
        EntityReferences<CompoundName> plantsRefs = provider(new Plants(),
                CompoundName.class,
                Map.of(THYMOL_NAME, List.of(CALIFORNIA_PIPEVINE)));
        Catalog catalog = CatalogAssembly.from(List.of(), List.of(plantsRefs));

        Map<DomainId, List<EntityRef>> result = catalog.findReferencesTo(THYMOL_NAME);

        assertThatThrownBy(() -> result.put(new Insects(), List.of()))
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> result.get(new Plants()).add(BORAGE))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    // -----------------------------------------------------------------
    // Open-DomainId slug uniqueness (M3)
    // -----------------------------------------------------------------

    @Test
    void duplicateSlugAcrossDistinctDomainTypesFailsAtAssembly() {
        record RoguePlants() implements DomainId {
            @Override
            public String value() {
                return "plants";
            }
        }
        CatalogContribution legitimate = contribution(new Plants(), entity(BORAGE, "borage"));
        CatalogContribution rogue = contribution(new RoguePlants(), entity(CALIFORNIA_PIPEVINE, "shared"));

        assertThatThrownBy(() -> CatalogAssembly.from(List.of(legitimate, rogue), List.of()))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("[CatalogAssembly.recordSlug.uniqueDomainSlug]");
    }

    @Test
    void duplicateSlugBetweenContributionAndProviderFailsAtAssembly() {
        record RoguePlants() implements DomainId {
            @Override
            public String value() {
                return "plants";
            }
        }
        CatalogContribution contribution = contribution(new Plants(), entity(BORAGE, "borage"));
        EntityReferences<CompoundName> rogueProvider = provider(new RoguePlants(),
                CompoundName.class, Map.of());

        assertThatThrownBy(() -> CatalogAssembly.from(List.of(contribution), List.of(rogueProvider)))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("[CatalogAssembly.recordSlug.uniqueDomainSlug]");
    }

    @Test
    void sameDomainAcrossMultipleContributionsAndProvidersIsLegal() {
        CatalogContribution first = contribution(new Plants(), entity(BORAGE, "borage"));
        CatalogContribution second = contribution(new Plants(), entity(CALIFORNIA_PIPEVINE, "pipevine"));
        EntityReferences<CompoundName> refs = provider(new Plants(),
                CompoundName.class, Map.of());

        Catalog catalog = CatalogAssembly.from(List.of(first, second), List.of(refs));

        assertThat(catalog.search("borage").stream())
                .extracting(SearchHit::target)
                .containsExactly(BORAGE);
    }

    @Test
    void searchOnlyCatalogStillExposesEmptyInverseSurface() {
        Catalog catalog = CatalogAssembly.from(contribution(new Plants(),
                entity(BORAGE, "borage")));

        assertThat(catalog.domainsReferencing(CompoundName.class)).isEmpty();
        assertThat(catalog.findReferencesTo(THYMOL_NAME)).isEmpty();
    }

    /** A null is a caller's mistake, counted once at {@code WARN}; a blank slug is one nothing has, not counted. */
    @Test
    void aMissingSlugTypeOrTarget_isAnsweredEmpty_andCountedOnce() {
        Catalog catalog = CatalogAssembly.from(List.of(), List.of());

        assertThat(catalog.findBySlug(null)).isEmpty();
        assertThat(catalog.findBySlug("  ")).isEmpty();
        assertThat(catalog.domainsReferencing(null)).isEmpty();
        assertThat(catalog.findReferencesTo(null)).isEmpty();

        assertThat(counts.violations("InMemoryCatalog.findBySlug.slug")).hasSize(1);
        assertThat(counts.violations("InMemoryCatalog.domainsReferencing.referenceType")).hasSize(1);
        assertThat(counts.violations("InMemoryCatalog.findReferencesTo.target")).hasSize(1);
        assertThat(counts.all()).filteredOn(count -> count.name().startsWith("ReferenceRouting.")).isEmpty();
    }

    @Test
    void assembly_ofAMissingList_isRefused() {
        assertThatThrownBy(() -> CatalogAssembly.from(null, List.of())).isInstanceOf(InvariantViolationException.class);
        assertThat(counts.violations("CatalogAssembly.from.contributions")).hasSize(1);
    }
}
