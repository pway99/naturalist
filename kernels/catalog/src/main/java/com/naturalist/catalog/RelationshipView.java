package com.naturalist.catalog;

import com.naturalist.ddd.NamedValues;
import com.naturalist.ddd.ReadModel;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import static com.naturalist.observability.Rules.only;

/**
 * A {@link Neighbourhood} as a reader sees it: every entry named and kinded in words, every link in words, and the
 * questions that lead on from the focus. What the console's home page draws and what the naturalist app's API answers,
 * so both draw from one shape (ADR-030 D4).
 *
 * @param focus     the id of the entry at the centre, {@code domain/slug}; its node comes first
 * @param questions one for each kind of link the focus has, in each direction, what leads furthest first; empty when no
 *                  link touches the focus
 * @param complete  false when some domain could not answer: links may be missing, and an entry may be catalogued that
 *                  is not known here, so no reader may take their absence for a fact
 */
public record RelationshipView(String focus, List<RelationshipNode> nodes, List<RelationshipLink> links,
                               List<RelationshipQuestion> questions, boolean complete)
        implements ReadModel {

    private static final Observer observer = Observer.forClass(RelationshipView.class);

    /** A kind of link asked about at one of its ends: at the entry it is from, or at the one it is to. */
    private record Asked(LinkKind kind, boolean atFrom) {

        private String key() {
            return kind.key() + (atFrom ? "-from" : "-to");
        }

        private Description words() {
            return atFrom ? kind.askedOfFrom() : kind.askedOfTo();
        }

        private RelationCollection linksOf(EntityRef focus, RelationCollection links) {
            return atFrom ? links.startingAt(focus, kind) : links.endingAt(focus, kind);
        }

        private EntityRef answerOf(Relation link) {
            return atFrom ? link.to() : link.from();
        }
    }

    /** Every question there is, in the order they are asked: what leads furthest first (Pat, 2026-12-30). */
    private static final List<Asked> IN_ORDER = List.of(
            new Asked(LinkKind.LARVA_EATS, true),
            new Asked(LinkKind.DRINKS_NECTAR, true),
            new Asked(LinkKind.STORES_AS_ARMOUR, true),
            new Asked(LinkKind.MAKES, true),
            new Asked(LinkKind.STORES_AS_ARMOUR, false),
            new Asked(LinkKind.LARVA_EATS, false),
            new Asked(LinkKind.DRINKS_NECTAR, false),
            new Asked(LinkKind.MAKES, false),
            new Asked(LinkKind.CONTAINS, true),
            new Asked(LinkKind.CONTAINS, false),
            new Asked(LinkKind.PROTECTED_BY, true),
            new Asked(LinkKind.PROTECTED_BY, false));

    /** The catalogued answers first, then by label; the id settles two of the same name. */
    private static final Comparator<RelationshipNode> KNOWN_THEN_LABEL =
            Comparator.comparing(RelationshipNode::known, Comparator.reverseOrder())
                    .thenComparing(node -> NamedValues.value(node.label()), String.CASE_INSENSITIVE_ORDER)
                    .thenComparing(RelationshipNode::id);

    /**
     * A broken node or link our own graph handed over is counted at WARN and left out, so the rest still draws; only
     * what the view cannot be built without (the neighbourhood, its focus and lists, the linkers) throws.
     */
    public static RelationshipView of(Neighbourhood neighbourhood, EntityRefLinker linker,
                                      SightingLinker sightings) {
        MethodObserver methodObserver = observer.forMethod("of");
        methodObserver.arguments(i -> i
                .notNull(linker, "linker")
                .notNull(sightings, "sightings")
                .readModel(neighbourhood, "neighbourhood", only(Neighbourhood::focus))
                .isTrue(neighbourhood, Neighbourhood::hasItsParts, "hasItsParts"))
                .throwWhenInvalid();

        Map<EntityRef, DisplayName> labels = new HashMap<>();
        Map<EntityRef, RelationshipNode> drawn = new LinkedHashMap<>();
        neighbourhood.nodes().stream()
                .filter(methodObserver.validArguments(Level.WARN, (s, node) -> s.valueObject(node, "node")))
                .forEach(node -> {
                    drawn.put(node.ref(), RelationshipNode.of(node.ref(), node.summary(), linker, sightings));
                    NodeSummary summary = node.summary();
                    if (summary != null) labels.put(node.ref(), summary.label());
                });
        RelationCollection kept = RelationCollection.of(neighbourhood.relations().stream()
                .filter(methodObserver.validArguments(Level.WARN, (s, relation) -> s.valueObject(relation, "relation")))
                .filter(methodObserver.validState(Level.WARN, (s, relation) -> s.isTrue(
                        drawn.containsKey(relation.from()) && drawn.containsKey(relation.to()), "relationEndsAreNodes")))
                .toList());
        List<RelationshipLink> links = kept.stream()
                .map(relation -> new RelationshipLink(RelationshipNode.idOf(relation.from()),
                        RelationshipNode.idOf(relation.to()), relation.label(), relation.why(),
                        inheritedLabel(relation.inheritedFrom(), labels)))
                .toList();
        // a link from an entry to itself is drawn, but as a question it would lead nowhere
        RelationCollection leadingAway = RelationCollection.of(kept.stream()
                .filter(methodObserver.validArguments(Level.WARN, (i, relation) -> i.isTrue(
                        !relation.from().equals(relation.to()), "linkLeadsAway")))
                .toList());
        return new RelationshipView(RelationshipNode.idOf(neighbourhood.focus()), List.copyOf(drawn.values()), links,
                questionsAt(neighbourhood.focus(), leadingAway, drawn, labels), neighbourhood.complete());
    }

    /** The questions {@code links} ask at {@code focus}, in order; a question no link answers is not asked. */
    private static List<RelationshipQuestion> questionsAt(EntityRef focus, RelationCollection links,
                                                          Map<EntityRef, RelationshipNode> drawn,
                                                          Map<EntityRef, DisplayName> labels) {
        List<RelationshipQuestion> questions = new ArrayList<>();
        for (Asked asked : IN_ORDER) {
            RelationCollection answering = asked.linksOf(focus, links);
            if (answering.isEmpty()) continue;
            Description shared = answering.sharedWhy();
            List<RelationshipAnswer> answers = answering.stream()
                    .sorted(Comparator.comparing(link -> drawn.get(asked.answerOf(link)), KNOWN_THEN_LABEL))
                    .map(link -> new RelationshipAnswer(RelationshipNode.idOf(asked.answerOf(link)),
                            shared == null ? link.why() : null, inheritedLabel(link.inheritedFrom(), labels)))
                    .toList();
            questions.add(new RelationshipQuestion(asked.key(), asked.words(), shared, answers));
        }
        return List.copyOf(questions);
    }

    /** True when the first node is the focus; vacuously true while the nodes are missing (counted on their own). */
    public boolean focusFirst() {
        if (nodes == null || nodes.isEmpty()) return nodes == null;
        RelationshipNode first = nodes.getFirst();
        return first != null && first.id().equals(focus);
    }

    /** True when both ends of every link are nodes; vacuously true while either list is missing. */
    public boolean linkEndsAreNodes() {
        if (nodes == null || links == null) return true;
        Set<String> ids = new HashSet<>();
        for (RelationshipNode node : nodes) {
            if (node != null) ids.add(node.id());
        }
        for (RelationshipLink link : links) {
            if (link != null && !(ids.contains(link.from()) && ids.contains(link.to()))) return false;
        }
        return true;
    }

    /** True when every answer is a node, and none is the focus; vacuously true while either list is missing. */
    public boolean answersAreOtherNodes() {
        if (nodes == null || questions == null) return true;
        Set<String> others = nodes.stream()
                .filter(Objects::nonNull)
                .map(RelationshipNode::id)
                .filter(id -> !Objects.equals(id, focus))
                .collect(Collectors.toSet());
        return questions.stream()
                .filter(question -> question != null && question.answers() != null)
                .flatMap(question -> question.answers().stream())
                .filter(Objects::nonNull)
                .allMatch(answer -> others.contains(answer.id()));
    }

    /** The owner's label when it is a node, else its slug with the first letter capitalised. */
    private static @Nullable DisplayName inheritedLabel(@Nullable EntityRef owner, Map<EntityRef, DisplayName> labels) {
        if (owner == null) return null;
        DisplayName label = labels.get(owner);
        if (label != null) return label;
        String slug = owner.displayLabel();
        return DisplayName.of(StringUtils.capitalize(slug));
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notBlank(focus, "focus")
                .observableCollection(nodes, "nodes")
                .observableCollection(links, "links")
                .observableCollection(questions, "questions")
                .isTrue(focusFirst(), "focusFirst")
                .isTrue(linkEndsAreNodes(), "linkEndsAreNodes")
                .isTrue(answersAreOtherNodes(), "answersAreOtherNodes");
    }
}
