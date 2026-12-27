package com.naturalist.insects;

import com.naturalist.data.Transaction;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.MethodObserver;
import com.naturalist.taxonomy.OrganismFeatureAssignment;

import java.util.ArrayList;
import java.util.List;

/**
 * Writes one rank's background description atomically: the rank's new description, then each of its features in the
 * writer's order and the rank's assignment to it. A failure anywhere rolls the whole rank back, so it keeps the
 * placeholder and the features of a description it does not hold are never kept.
 *
 * <p>Features are saved, not inserted, as identification saves them: a value the catalogue already holds is reused
 * (exact string match only). Writes through the {@link InsectEntityCommands} bundle, so the description command can
 * depend on this transaction without a constructor cycle.
 */
@DomainService
class InsectRankDescriptionTransaction extends Transaction<DescribedInsectRank> {

    private final InsectEntityCommands commands;

    InsectRankDescriptionTransaction(InsectEntityCommands commands) {
        this.commands = commands;
    }

    @Override
    protected void doExecute(DescribedInsectRank described) {
        MethodObserver methodObserver = observer().forMethod("doExecute");
        // every feature is checked before anything is written, so a feature that breaks the catalogue's rules leaves
        // the rank untouched wherever the write runs
        List<InsectFeature> features = new ArrayList<InsectFeature>();
        for (String value : described.features()) {
            InsectFeature feature = InsectFeature.of(InsectFeatureId.create(), value);
            methodObserver.state(s -> s.namedEntity(feature, "feature")).throwWhenInvalid();
            features.add(feature);
        }
        InsectRankName rank;
        if (described.order() != null) {
            commands.orders().update(described.order());
            rank = described.order().name();
        } else if (described.family() != null) {
            commands.families().update(described.family());
            rank = described.family().name();
        } else if (described.genus() != null) {
            commands.genera().update(described.genus());
            rank = described.genus().name();
        } else {
            // the aggregate holds exactly one rank: with no order, family or genus, the species
            InsectSpeciesInfo species = described.species();
            methodObserver.state(s -> s.namedEntity(species, "species")).throwWhenInvalid();
            commands.species().update(species);
            rank = species.name();
        }
        int ordinal = 0;
        for (InsectFeature feature : features) {
            // save() hands back the row it kept: an existing feature of the same value, or this one
            InsectFeature persisted = commands.features().save(feature);
            methodObserver.state(s -> s.namedEntity(persisted, "persisted")).throwWhenInvalid();
            OrganismFeatureAssignment<InsectFeatureAssignmentId, InsectFeatureId, InsectRankName> featureAssignment =
                    OrganismFeatureAssignment.of(InsectFeatureAssignmentId.create(), persisted.id(), rank, ordinal++);
            methodObserver.state(s -> s.namedEntity(featureAssignment, "featureAssignment")).throwWhenInvalid();
            commands.featureAssignments().save(featureAssignment);
        }
    }
}
