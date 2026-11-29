package com.naturalist.insects;

import com.naturalist.data.Transaction;
import com.naturalist.ddd.NamedValues;
import com.naturalist.fieldnotes.Description;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.taxonomy.OrganismFeatureAssignment;
import com.naturalist.taxonomy.TaxonomicClassification;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Persists a {@link CatalogIdentification} aggregate atomically — ensuring
 * the full Linnaean path up to the identified rank exists before inserting
 * the image and field observation.
 *
 * <p>Idempotent for the identified entity: if it already exists in the catalog,
 * it is left untouched and only the image, observation, and features are
 * persisted (the image and observation are always inserted; features are
 * saved — see below). Parent ranks follow the same pattern — existing ranks
 * are never overwritten.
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
 * <p>Writes through the {@link InsectEntityCommands} bundle, not
 * {@link InsectCommand}, so use cases composed into the command namespace can
 * depend on this transaction without a constructor cycle.
 */
@DomainService
class InsectCatalogIdentificationTransaction extends Transaction<CatalogIdentification> {

    private static final Description PLACEHOLDER = new Description(
            "Identified via vision — description pending.",
            "Identified via vision — description pending.",
            "Identified via vision — description pending.",
            "Identified via vision — description pending.");

    private final InsectEntityCommands commands;
    private final InsectQuery insectQuery;

    InsectCatalogIdentificationTransaction(InsectEntityCommands commands, InsectQuery insectQuery) {
        Objects.requireNonNull(commands, "commands");
        Objects.requireNonNull(insectQuery, "insectQuery");
        this.commands = commands;
        this.insectQuery = insectQuery;
    }

    @Override
    protected void doExecute(CatalogIdentification identification) {
        TaxonomicClassification taxonomy = identification.taxonomy();
        IdentifiedRankEntity identifiedEntity = identification.identifiedEntity();
        Map<InsectRankName, Description> parentDescriptions = identification.parentDescriptions();

        // 1. Resolve the parent ranks ABOVE the identified rank, top-down
        //    (order → family → genus), so the upward FK the identified entity
        //    carries already resolves when step 2 inserts it.
        resolveParentRanks(identifiedEntity, taxonomy, parentDescriptions);

        // 2. Insert identified rank entity if new. Step 1 never touches the
        //    identified rank itself, so this insert — the only one carrying
        //    the identification's real description — can never be shadowed by
        //    a PLACEHOLDER parent-resolve row.
        insertIdentifiedEntity(identifiedEntity);

        // 3. Insert image and observation
        commands.images().insert(identification.image());
        commands.observations().insert(identification.observation());

        // 4. Save features and assignments -- save(), not insert(). A feature
        //    string that already exists in the catalog (very likely on a
        //    re-identification of the same rank -- the same taxon tends to
        //    yield the same field marks) is matched by InsectFeature's "value"
        //    unique constraint and its existing row is reused; insert() would
        //    throw UniqueConstraintException there and fail the whole
        //    transaction. This is a same-string match only -- two feature
        //    strings that differ at all (e.g. punctuation variants) remain two
        //    separate rows here. That is not dedup, it is "don't fail on an
        //    exact repeat"; semantic near-duplicate merging is handled upstream
        //    by InsectIdentificationCommandImpl's reuse-aware resolution (feature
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
                OrganismFeatureAssignment<InsectFeatureAssignmentId, InsectFeatureId, InsectRankName> remapped =
                        OrganismFeatureAssignment.of(
                                assignment.id(), resolvedFeatureId, assignment.rankName(), assignment.ordinal());
                observer().state("doExecute", s -> s.namedEntity(remapped, "remappedAssignment"))
                        .throwWhenInvalid();
                toSave = remapped;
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
     * the family — and resolving that here would write a {@link #PLACEHOLDER}
     * -described row that {@link #insertIdentifiedEntity} would then skip over,
     * shadowing the real description. The switch is exhaustive over
     * {@link IdentifiedRankEntity}, so a new rank permit must decide its parents
     * here rather than silently inheriting the wrong set.
     */
    private void resolveParentRanks(IdentifiedRankEntity identifiedEntity,
                                    TaxonomicClassification taxonomy,
                                    Map<InsectRankName, Description> parentDescriptions) {
        switch (identifiedEntity) {
            case IdentifiedRankEntity.Order ignored -> {
                // nothing above order
            }
            case IdentifiedRankEntity.Family ignored ->
                resolveOrder(taxonomy, parentDescriptions);
            case IdentifiedRankEntity.Genus ignored ->
                resolveFamily(taxonomy, resolveOrder(taxonomy, parentDescriptions), parentDescriptions);
            case IdentifiedRankEntity.Species ignored -> {
                InsectOrderName orderName = resolveOrder(taxonomy, parentDescriptions);
                InsectFamilyName familyName = resolveFamily(taxonomy, orderName, parentDescriptions);
                // A species identification always carries its genus (the species'
                // own genusName is derived from it upstream). Absent it there is no
                // genus to resolve, and the species insert below reports the
                // unresolved FK by name rather than failing here. A missing genus is counted.
                if (!observer().state("resolveParentRanks", s -> s.namedValue(taxonomy.genus(), "genus"))
                        .observe(Level.WARN)
                        .isNotValid()) {
                    resolveGenus(taxonomy, familyName, parentDescriptions);
                }
            }
        }
    }

    private void insertIdentifiedEntity(IdentifiedRankEntity entity) {
        switch (entity) {
            case IdentifiedRankEntity.Species(InsectSpeciesInfo species) -> {
                if (insectQuery.species().getByName(species.name()).isEmpty()) {
                    commands.species().insert(species);
                }
            }
            case IdentifiedRankEntity.Genus(InsectGenusInfo genus) -> {
                if (insectQuery.genera().getByName(genus.name()).isEmpty()) {
                    commands.genera().insert(genus);
                }
            }
            case IdentifiedRankEntity.Family(InsectFamilyInfo family) -> {
                if (insectQuery.families().getByName(family.name()).isEmpty()) {
                    commands.families().insert(family);
                }
            }
            case IdentifiedRankEntity.Order(InsectOrderInfo order) -> {
                if (insectQuery.orders().getByName(order.name()).isEmpty()) {
                    commands.orders().insert(order);
                }
            }
        }
    }

    private InsectOrderName resolveOrder(TaxonomicClassification taxonomy,
                                         Map<InsectRankName, Description> parentDescriptions) {
        MethodObserver methodObserver = observer().forMethod("resolveOrder");
        methodObserver.state(s -> s.namedValue(taxonomy.order(), "order")).throwWhenInvalid();
        String orderSlug = NamedValues.value(taxonomy.order()).toLowerCase(Locale.ROOT);
        InsectOrderName orderName = InsectOrderName.of(orderSlug);
        if (insectQuery.orders().getByName(orderName).isEmpty()) {
            Description description = parentDescriptions.getOrDefault(orderName, PLACEHOLDER);
            InsectOrderInfo order = new InsectOrderInfo(orderName, taxonomy.order(), description, Set.of(), null);
            methodObserver.state(s -> s.namedEntity(order, "orderInfo")).throwWhenInvalid();
            commands.orders().insert(order);
        }
        return orderName;
    }

    private InsectFamilyName resolveFamily(TaxonomicClassification taxonomy,
                                           InsectOrderName orderName,
                                           Map<InsectRankName, Description> parentDescriptions) {
        MethodObserver methodObserver = observer().forMethod("resolveFamily");
        methodObserver.state(s -> s.namedValue(taxonomy.family(), "family")).throwWhenInvalid();
        String familySlug = NamedValues.value(taxonomy.family()).toLowerCase(Locale.ROOT);
        InsectFamilyName familyName = InsectFamilyName.of(familySlug);
        if (insectQuery.families().getByName(familyName).isEmpty()) {
            Description description = parentDescriptions.getOrDefault(familyName, PLACEHOLDER);
            InsectFamilyInfo family = new InsectFamilyInfo(
                    familyName, orderName, taxonomy.family(), description, Set.of(), null);
            methodObserver.state(s -> s.namedEntity(family, "familyInfo")).throwWhenInvalid();
            commands.families().insert(family);
        }
        return familyName;
    }

    private void resolveGenus(TaxonomicClassification taxonomy,
                              InsectFamilyName familyName,
                              Map<InsectRankName, Description> parentDescriptions) {
        String genusSlug = NamedValues.value(taxonomy.genus()).toLowerCase(Locale.ROOT);
        InsectGenusName genusName = InsectGenusName.of(genusSlug);
        if (insectQuery.genera().getByName(genusName).isEmpty()) {
            Description description = parentDescriptions.getOrDefault(genusName, PLACEHOLDER);
            InsectGenusInfo genus = new InsectGenusInfo(
                    genusName, familyName, taxonomy.genus(), description, Set.of(), null);
            observer().state("resolveGenus", s -> s.namedEntity(genus, "genusInfo")).throwWhenInvalid();
            commands.genera().insert(genus);
        }
    }
}
