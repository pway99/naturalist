package com.naturalist.clades;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.ddd.NamedEntity;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ddd.ValueObject;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Constraints;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

/**
 * A branch of the tree of life worth stopping at: what a student learns there, bookmarked on EOL's tree. The persisted
 * root of the {@link Clade} aggregate, which adds the {@link CladeReference}s that recognise it.
 * <p>
 * EOL's Dynamic Hierarchy owns the tree's shape: every node, its parent and its rank. A clade copies none of it.
 * It exists because it has something to teach ({@link #description()}), and its {@link #placement()} says where it
 * sits on EOL's tree:
 * <ul>
 *   <li>{@link OnEol}: a bookmark on one EOL node (Anthophila, Rosids). EOL supplies its position.</li>
 *   <li>{@link BetweenRungs}: a published group EOL's tree does not have (Fabids, Troidini), placed by the EOL node
 *   above it and the EOL nodes it gathers below. It is shown to a student flagged as "not in EOL's tree", with the
 *   references that recognise it, so its {@link Clade} must carry at least one.</li>
 * </ul>
 * Every clade is therefore accountable to a source: an EOL page id, or a reference. {@link #displayName()} is ours
 * and may differ from EOL's name for the same node ("Holometabola" on EOL's Endopterygota). The EOL nodes are part of
 * the placement value, not references: they point at EOL's tree, not at objects this app stores. Design:
 * {@code docs/plans/2026-12-08-clades-domain-design.md}.
 * <p>
 * Rules that span clades (one bookmark per EOL node; between-rungs clades under one node nest or stay apart) are
 * the {@link CladeCommand}'s, since a record cannot see the others.
 */
public record CladeInfo(
        CladeName name,
        String displayName,
        Description description,
        Placement placement
) implements NamedEntity<CladeName> {

    /** The longest display name the store holds (the {@code clade.display_name} column). */
    public static final Integer MAX_DISPLAY_NAME_LENGTH = 128;

    /** The longest EOL page id the store holds (the {@code eol_node} columns); EOL's ids are a few digits long. */
    public static final Integer MAX_EOL_NODE_LENGTH = 32;

    public static CladeInfo of(CladeName name, String displayName, Description description, Placement placement) {
        return new CladeInfo(name, displayName, description, placement);
    }

    public CladeInfo withDisplayName(String value) {
        return new CladeInfo(name, value, description, placement);
    }

    public CladeInfo withDescription(Description value) {
        return new CladeInfo(name, displayName, value, placement);
    }

    public CladeInfo withPlacement(Placement value) {
        return new CladeInfo(name, displayName, description, value);
    }

    /** A clade EOL's tree does not have, which the student sees flagged. */
    @JsonIgnore
    public boolean isBetweenRungs() {
        return placement instanceof BetweenRungs;
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityName(name, "name")
                .notBlank(displayName, "displayName")
                .maxLength(displayName, MAX_DISPLAY_NAME_LENGTH, "displayName")
                .valueObject(description, "description")
                .valueObject(placement, "placement");
    }

    /** Where a clade sits on EOL's tree. */
    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "kind")
    @JsonSubTypes({
            @JsonSubTypes.Type(value = OnEol.class, name = "ON_EOL"),
            @JsonSubTypes.Type(value = BetweenRungs.class, name = "BETWEEN_RUNGS")
    })
    public sealed interface Placement extends ValueObject permits OnEol, BetweenRungs {

        /** Every EOL node this placement names. */
        @JsonIgnore
        Set<EolPageId> nodes();
    }

    /** A bookmark on one EOL node. */
    public record OnEol(EolPageId node) implements Placement {

        public static OnEol of(EolPageId node) {
            return new OnEol(node);
        }

        @Override
        public Set<EolPageId> nodes() {
            return node == null ? Set.of() : Set.of(node);
        }

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .namedValue(node, "node")
                    .whenNotNull(node, n -> n.maxLength(NamedValues.value(node), MAX_EOL_NODE_LENGTH, "node"));
        }
    }

    /**
     * A clade EOL's tree does not have: it sits under {@code upper} and gathers {@code lower}. {@code lower} lists
     * the EOL nodes we have met inside it, not every one, and grows as identification meets more; an EOL node under
     * {@code upper} that no {@code lower} names shows directly under {@code upper} until someone places it.
     */
    public record BetweenRungs(EolPageId upper, Set<EolPageId> lower) implements Placement {

        public static BetweenRungs of(EolPageId upper, Set<EolPageId> lower) {
            return new BetweenRungs(upper, lower);
        }

        @Override
        public Set<EolPageId> nodes() {
            Set<EolPageId> nodes = new HashSet<>();
            if (upper != null) {
                nodes.add(upper);
            }
            if (lower != null) {
                lower.stream().filter(Objects::nonNull).forEach(nodes::add);
            }
            return Set.copyOf(nodes);
        }

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .namedValue(upper, "upper")
                    .whenNotNull(upper, u -> u.maxLength(NamedValues.value(upper), MAX_EOL_NODE_LENGTH, "upper"))
                    .notEmpty(lower, "lower")
                    .whenNotNull(lower, l -> l
                            .namedValueCollection(lower, "lower")
                            .isTrue(lowerFitsTheStore(), "lower")
                            .isTrue(upperNotInLower(), "upperNotInLower"));
        }

        /** No lower node is longer than the store holds. A null one is left to the nodes' own rule. */
        private boolean lowerFitsTheStore() {
            return lower.stream()
                    .filter(Objects::nonNull)
                    .allMatch(node -> NamedValues.value(node).length() <= MAX_EOL_NODE_LENGTH);
        }

        /** The node above the clade is not also one it gathers below. */
        private boolean upperNotInLower() {
            return upper == null || !lower.contains(upper);
        }
    }
}
