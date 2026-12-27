package com.naturalist.insects;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.clades.CladeName;
import com.naturalist.data.Transaction;
import com.naturalist.ddd.NamedValues;
import com.naturalist.fieldnotes.Description;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.taxonomy.OrganismFeatureAssignment;
import com.naturalist.taxonomy.TaxonomicClassification;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Persists a {@link CatalogIdentification} aggregate atomically — ensuring
 * the full Linnaean path up to the identified rank exists before saving
 * the features.
 *
 * <p>It reads nothing: which ranks are new was decided when the aggregate was prepared
 * ({@link CatalogIdentification#held}). A rank held then, the identified one included, is left untouched. Every other
 * one is an insert, so a rank catalogued since then is refused by its key, never overwritten, and nothing is saved.
 *
 * <p>Parent-rank resolution is conditional on the identified rank: a family-level
 * identification resolves only the parent order, not the family or genus itself
 * (those are the identified entity's concern). A species-level identification
 * resolves order → family → genus before inserting the species.
 *
 * <p>Features and their rank assignments are persisted via {@code save()}, not
 * {@code insert()}: a repeated exact feature value (e.g. the same taxon
 * re-identified) reuses the existing {@link InsectFeature} row rather than
 * failing the whole transaction on its unique {@code value} constraint. This
 * is exact-string matching only, not semantic deduplication — see the
 * step-4 comment in {@link #doExecute} for what it does and does not cover.
 *
 * <p>The aggregate's citations are not written here: {@link InsectIdentificationReceiver#commit} returns them once
 * this transaction has saved the ranks.
 *
 * <p>Writes through the {@link InsectEntityCommands} bundle, not
 * {@link InsectCommand}, so use cases composed into the command namespace can
 * depend on this transaction without a constructor cycle.
 */
@DomainService
class InsectCatalogIdentificationTransaction extends Transaction<CatalogIdentification> {

    /** Where a rank new to the catalogue is placed when nothing above it is: every insect is in Insecta. */
    private static final CladeName INSECTA = CladeName.of("insecta");

    private final InsectEntityCommands commands;

    InsectCatalogIdentificationTransaction(InsectEntityCommands commands) {
        this.commands = commands;
    }

    @Override
    protected void doExecute(CatalogIdentification identification) {
        TaxonomicClassification taxonomy = identification.taxonomy();
        IdentifiedRank identifiedRank = identification.identifiedRank();

        // 1. Resolve the parent ranks ABOVE the identified rank, top-down
        //    (order → family → genus), so the upward FK the identified entity
        //    carries already resolves when step 2 inserts it.
        @Nullable CladeName parentPlacement = resolveParentRanks(identifiedRank, taxonomy,
                identification.parentPages(), identification.held());

        // 2. Insert identified rank entity if new. Step 1 never touches the
        //    identified rank itself, so this insert — the only one carrying
        //    the identification's real description — can never be shadowed by
        //    a placeholder parent-resolve row.
        insertIdentifiedRank(identifiedRank, parentPlacement, identification.held());

        // 3. Save features and assignments -- save(), not insert(). A feature
        //    string that already exists in the catalog (very likely on a
        //    re-identification of the same rank -- the same taxon tends to
        //    yield the same field marks) is matched by InsectFeature's "value"
        //    unique constraint and its existing row is reused; insert() would
        //    throw UniqueConstraintException there and fail the whole
        //    transaction. This is a same-string match only -- two feature
        //    strings that differ at all (e.g. punctuation variants) remain two
        //    separate rows here. That is not dedup, it is "don't fail on an
        //    exact repeat"; semantic near-duplicate merging is handled upstream
        //    by InsectIdentificationReceiver's reuse-aware resolution (feature
        //    search + a clarification turn) before the transaction runs.
        //
        //    save()'s unique-constraint branch discards the id resolveFeatures()
        //    minted for a matched feature and reuses the existing row's id
        //    instead (see TestEntitySource#save). The assignments built
        //    alongside that feature in resolveFeatures() were built with the
        //    now-discarded id, so they are remapped to the id save() actually
        //    persisted before being saved themselves -- otherwise an assignment
        //    would carry a featureId that was never written (a dangling FK).
        //    Assignments are saved, not inserted, for the same reason as
        //    features: the (featureId, rankName) pair from a re-identification
        //    is likely to already exist once the featureId above is remapped
        //    to the existing feature.
        HashMap<InsectFeatureId, InsectFeatureId> resolvedFeatureIds = new HashMap<InsectFeatureId, InsectFeatureId>();
        for (InsectFeature feature : identification.newFeatures()) {
            InsectFeature persisted = commands.features().save(feature);
            resolvedFeatureIds.put(feature.id(), persisted.id());
        }
        for (OrganismFeatureAssignment<InsectFeatureAssignmentId, InsectFeatureId, InsectRankName> assignment : identification.featureAssignments()) {
            InsectFeatureId resolvedFeatureId = resolvedFeatureIds.getOrDefault(
                    assignment.featureId(), assignment.featureId());
            OrganismFeatureAssignment<InsectFeatureAssignmentId, InsectFeatureId, InsectRankName> toSave = assignment;
            if (!resolvedFeatureId.equals(assignment.featureId())) {
                OrganismFeatureAssignment<InsectFeatureAssignmentId, InsectFeatureId, InsectRankName> remappedAssignment =
                        OrganismFeatureAssignment.of(
                                assignment.id(), resolvedFeatureId, assignment.rankName(), assignment.ordinal());
                observer().state("doExecute", s -> s.namedEntity(remappedAssignment, "remappedAssignment"))
                        .throwWhenInvalid();
                toSave = remappedAssignment;
            }
            commands.featureAssignments().save(toSave);
        }
    }

    /**
     * Ensures every rank strictly above the identified rank exists, inserted
     * top-down so each resolve's own upward FK is already satisfied when it runs.
     *
     * <p>Which ranks count as parents is decided by the <em>identified rank</em>,
     * not by which taxonomy components happen to be populated. A family-level
     * identification carries a non-null {@code taxonomy.family()} — it <em>is</em>
     * the family — and resolving that here would write a {@link Description#PLACEHOLDER}
     * -described row that {@link #insertIdentifiedRank} would then skip over,
     * shadowing the real description. The switch is exhaustive over
     * {@link IdentifiedRank}, so a new rank permit must decide its parents
     * here rather than silently inheriting the wrong set.
     *
     * <p>Returns the placement of the identified rank's catalogue parent, which a new identified rank
     * takes: null when it has no parent (an order) or the parent has no placement.
     */
    private @Nullable CladeName resolveParentRanks(IdentifiedRank identifiedRank,
                                                   TaxonomicClassification taxonomy,
                                                   Map<InsectRankName, EolPageId> pages, HeldRanks held) {
        return switch (identifiedRank) {
            // nothing above order
            case IdentifiedRank.Order ignored -> null;
            case IdentifiedRank.Family ignored ->
                resolveOrder(taxonomy, pages, held).placedIn();
            case IdentifiedRank.Genus ignored ->
                resolveFamily(taxonomy, resolveOrder(taxonomy, pages, held), pages, held).placedIn();
            case IdentifiedRank.Species ignored -> {
                InsectOrderInfo order = resolveOrder(taxonomy, pages, held);
                InsectFamilyInfo family = resolveFamily(taxonomy, order, pages, held);
                // A species identification always carries its genus (the species'
                // own genusName is derived from it upstream). Absent it there is no
                // genus to resolve, and the species insert below reports the
                // unresolved FK by name rather than failing here. A missing genus is counted.
                if (observer().state("resolveParentRanks", s -> s.namedValue(taxonomy.genus(), "genus"))
                        .observe(Level.WARN)
                        .isNotValid()) {
                    yield family.placedIn();
                }
                yield resolveGenus(taxonomy, family, pages, held).placedIn();
            }
        };
    }

    /**
     * The clade a rank new to the catalogue is placed in, from its catalogue parent's placement. The
     * identification does not yet place a rank from its own EOL lineage (EOL identification design, step 3),
     * so every new rank comes here: it takes its parent's placement (as Bagrada took Hemiptera through
     * Pentatomidae), and with no placed parent the Insecta floor. Both are placements the tree of life should
     * have answered, so each is counted.
     */
    private CladeName placementFromParent(@Nullable CladeName parentPlacement) {
        MethodObserver methodObserver = observer().forMethod("placementFromParent");
        methodObserver.refused("lineagePlaced").observe(Level.WARN);
        if (parentPlacement == null) {
            methodObserver.refused("parentPlaced").observe(Level.WARN);
            return INSECTA;
        }
        return parentPlacement;
    }

    /**
     * Inserts the identified rank if it is new. A new rank that arrives without a placement takes one from
     * {@code parentPlacement} ({@link #placementFromParent}); one that arrives placed keeps its own. A rank
     * already catalogued is left as it is, placement included.
     */
    private void insertIdentifiedRank(IdentifiedRank entity, @Nullable CladeName parentPlacement,
                                      HeldRanks held) {
        MethodObserver methodObserver = observer().forMethod("insertIdentifiedRank");
        switch (entity) {
            case IdentifiedRank.Species(InsectSpeciesInfo identified) -> {
                if (held.species() == null) {
                    InsectSpeciesInfo species = identified.placedIn() != null
                            ? identified : identified.withPlacedIn(placementFromParent(parentPlacement));
                    methodObserver.state(s -> s.namedEntity(species, "species")).throwWhenInvalid();
                    commands.species().insert(species);
                }
            }
            case IdentifiedRank.Genus(InsectGenusInfo identified) -> {
                if (held.genus() == null) {
                    InsectGenusInfo genus = identified.placedIn() != null
                            ? identified : identified.withPlacedIn(placementFromParent(parentPlacement));
                    methodObserver.state(s -> s.namedEntity(genus, "genus")).throwWhenInvalid();
                    commands.genera().insert(genus);
                }
            }
            case IdentifiedRank.Family(InsectFamilyInfo identified) -> {
                if (held.family() == null) {
                    InsectFamilyInfo family = identified.placedIn() != null
                            ? identified : identified.withPlacedIn(placementFromParent(parentPlacement));
                    methodObserver.state(s -> s.namedEntity(family, "family")).throwWhenInvalid();
                    commands.families().insert(family);
                }
            }
            case IdentifiedRank.Order(InsectOrderInfo identified) -> {
                if (held.order() == null) {
                    InsectOrderInfo order = identified.placedIn() != null
                            ? identified : identified.withPlacedIn(placementFromParent(parentPlacement));
                    methodObserver.state(s -> s.namedEntity(order, "order")).throwWhenInvalid();
                    commands.orders().insert(order);
                }
            }
        }
    }

    /**
     * The order, catalogued (new orders are placed by {@link #placementFromParent}, at the floor); a new one is saved
     * with its EOL page from {@code pages}.
     */
    private InsectOrderInfo resolveOrder(TaxonomicClassification taxonomy, Map<InsectRankName, EolPageId> pages,
                                         HeldRanks held) {
        MethodObserver methodObserver = observer().forMethod("resolveOrder");
        methodObserver.state(s -> s.namedValue(taxonomy.order(), "order")).throwWhenInvalid();
        if (held.order() != null) {
            return held.order();
        }
        String orderSlug = NamedValues.value(taxonomy.order()).toLowerCase(Locale.ROOT);
        InsectOrderName orderName = InsectOrderName.of(orderSlug);
        Description description = Description.PLACEHOLDER;
        InsectOrderInfo orderInfo = new InsectOrderInfo(
                orderName, taxonomy.order(), description, Set.of(), placementFromParent(null), pages.get(orderName));
        methodObserver.state(s -> s.namedEntity(orderInfo, "orderInfo")).throwWhenInvalid();
        commands.orders().insert(orderInfo);
        return orderInfo;
    }

    /** The family, catalogued; a new one takes {@code order}'s placement and its EOL page from {@code pages}. */
    private InsectFamilyInfo resolveFamily(TaxonomicClassification taxonomy,
                                           InsectOrderInfo order, Map<InsectRankName, EolPageId> pages,
                                           HeldRanks held) {
        MethodObserver methodObserver = observer().forMethod("resolveFamily");
        methodObserver.state(s -> s.namedValue(taxonomy.family(), "family")).throwWhenInvalid();
        if (held.family() != null) {
            return held.family();
        }
        String familySlug = NamedValues.value(taxonomy.family()).toLowerCase(Locale.ROOT);
        InsectFamilyName familyName = InsectFamilyName.of(familySlug);
        Description description = Description.PLACEHOLDER;
        InsectFamilyInfo familyInfo = new InsectFamilyInfo(familyName, order.name(), taxonomy.family(), description,
                Set.of(), placementFromParent(order.placedIn()), pages.get(familyName));
        methodObserver.state(s -> s.namedEntity(familyInfo, "familyInfo")).throwWhenInvalid();
        commands.families().insert(familyInfo);
        return familyInfo;
    }

    /** The genus, catalogued; a new one takes {@code family}'s placement and its EOL page from {@code pages}. */
    private InsectGenusInfo resolveGenus(TaxonomicClassification taxonomy,
                                         InsectFamilyInfo family, Map<InsectRankName, EolPageId> pages,
                                         HeldRanks held) {
        if (held.genus() != null) {
            return held.genus();
        }
        String genusSlug = NamedValues.value(taxonomy.genus()).toLowerCase(Locale.ROOT);
        InsectGenusName genusName = InsectGenusName.of(genusSlug);
        Description description = Description.PLACEHOLDER;
        InsectGenusInfo genusInfo = new InsectGenusInfo(genusName, family.name(), taxonomy.genus(), description,
                Set.of(), placementFromParent(family.placedIn()), pages.get(genusName));
        observer().state("resolveGenus", s -> s.namedEntity(genusInfo, "genusInfo")).throwWhenInvalid();
        commands.genera().insert(genusInfo);
        return genusInfo;
    }
}
