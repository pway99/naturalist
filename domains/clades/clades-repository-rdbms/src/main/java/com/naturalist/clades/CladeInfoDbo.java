package com.naturalist.clades;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.ddd.Enums;
import com.naturalist.ddd.NamedValues;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;

import java.util.Set;
import java.util.function.Consumer;

/**
 * Parent row of a {@link CladeInfo}. The placement flattens onto two columns: {@code placement_kind} names the
 * {@link CladeInfo.Placement} permit, and {@code eol_node} holds its one-node part (the bookmarked node, or the upper
 * boundary). A between-rungs clade's lower set is the {@link CladeLowerBoundaryDbo} child table, loaded in one batched
 * query. {@code id} is a DB-generated identity, populated on insert and never surfaced in the domain.
 */
@DboSchema(table = "clade", primaryKey = "id", unique = {"name"}, entity = CladeInfo.class)
final class CladeInfoDbo implements Dbo {

    /** The {@code placement_kind} values: one per {@link CladeInfo.Placement} permit. */
    enum PlacementKind {ON_EOL, BETWEEN_RUNGS}

    Long id;
    String name;
    String displayName;
    String placementKind;
    String eolNode;
    String descriptionPreschool;
    String descriptionElementary;
    String descriptionSecondary;
    String descriptionUniversity;

    private static final Observer observer = Observer.forClass(CladeInfoDbo.class);

    static CladeInfoDbo from(CladeInfo info) {
        observer.arguments("from", i -> i
                .namedEntity(info, "info"))
                .throwWhenInvalid();
        CladeInfoDbo d = new CladeInfoDbo();
        d.name = NamedValues.value(info.name());
        d.displayName = info.displayName();
        switch (info.placement()) {
            case CladeInfo.OnEol onEol -> {
                d.placementKind = PlacementKind.ON_EOL.name();
                d.eolNode = NamedValues.value(onEol.node());
            }
            case CladeInfo.BetweenRungs betweenRungs -> {
                d.placementKind = PlacementKind.BETWEEN_RUNGS.name();
                d.eolNode = NamedValues.value(betweenRungs.upper());
            }
        }
        Description desc = info.description();
        d.descriptionPreschool = desc.preschool();
        d.descriptionElementary = desc.elementary();
        d.descriptionSecondary = desc.secondary();
        d.descriptionUniversity = desc.university();
        return d;
    }

    CladeInfo toEntity(Set<EolPageId> lower) {
        MethodObserver methodObserver = observer.forMethod("toEntity");
        Set<EolPageId> lowerOrNone = methodObserver.arguments(i -> i
                .notNull(lower, "lower"))
                .observe(Level.WARN)
                .whenValid(() -> lower)
                .otherwise(Set::of);
        methodObserver.state(s -> s.observable(this, "row")).observe(Level.WARN);
        EolPageId node = EolPageId.of(eolNode);
        PlacementKind kind = Enums.named(PlacementKind.class, placementKind);
        // An unknown kind (counted on the row above) leaves the placement null, so the consumer sees an invalid
        // clade rather than one wrongly shaped as a bookmark.
        CladeInfo.Placement placement = kind == null ? null : switch (kind) {
            case ON_EOL -> CladeInfo.OnEol.of(node);
            case BETWEEN_RUNGS -> CladeInfo.BetweenRungs.of(node, lowerOrNone);
        };
        return CladeInfo.of(
                CladeName.of(name),
                displayName,
                new Description(
                        descriptionPreschool,
                        descriptionElementary,
                        descriptionSecondary,
                        descriptionUniversity),
                placement);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .kebabFormat(name, "name")
                .maxLength(name, 64, "name")
                .notBlank(displayName, "displayName")
                .maxLength(displayName, CladeInfo.MAX_DISPLAY_NAME_LENGTH, "displayName")
                .notBlank(placementKind, "placementKind")
                .enumValue(placementKind, PlacementKind.class, "placementKind")
                .notBlank(eolNode, "eolNode")
                .maxLength(eolNode, CladeInfo.MAX_EOL_NODE_LENGTH, "eolNode")
                .notBlank(descriptionPreschool, "descriptionPreschool")
                .notBlank(descriptionElementary, "descriptionElementary")
                .notBlank(descriptionSecondary, "descriptionSecondary")
                .notBlank(descriptionUniversity, "descriptionUniversity");
    }
}
