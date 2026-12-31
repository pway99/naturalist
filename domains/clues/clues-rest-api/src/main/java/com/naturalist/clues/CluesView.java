package com.naturalist.clues;

import com.naturalist.catalog.AppLinks;
import com.naturalist.catalog.DisplayName;
import com.naturalist.catalog.EntityRef;
import com.naturalist.catalog.RelationshipNode;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ddd.ReadModel;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.ScientificName;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import static com.naturalist.observability.Rules.only;

/**
 * {@link Clues} as the naturalist app reads them: each answer's entry as the id and the link the graph gives it.
 *
 * @param focus    the entry, as it was asked for ({@code insects/apis-mellifera})
 * @param clues    in the order they are shown
 * @param complete false when the records could not be read; then having no clues says nothing about the entry
 */
record CluesView(String focus, List<ClueView> clues, boolean complete) implements ReadModel {

    private static final Observer observer = Observer.forClass(CluesView.class);

    /**
     * One question, and the answer the app hides until it is asked for.
     *
     * @param kind what it asks about, as a slug: {@code eaten-by}, {@code flowers}, {@code young-on}, {@code visitors},
     *             {@code young-of} or {@code eats}
     */
    record ClueView(String kind, Description prompt, ClueAnswerView answer) implements ReadModel {

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .notBlank(kind, "kind")
                    .valueObject(prompt, "prompt")
                    .readModel(answer, "answer");
        }
    }

    /**
     * The organism a clue asks for, a {@link ClueAnswer}.
     *
     * @param id  {@code domain/slug}, the id the graph's {@code ?focus=} takes; null when it is not catalogued
     * @param url its page, the app's own or else the console's; null when neither has one
     */
    record ClueAnswerView(@Nullable String id, @Nullable String url, boolean focusable, DisplayName label,
                          ScientificName scientificName, Description says, int records, @Nullable Description invitation,
                          ClueCredit credit) implements ReadModel {

        /** True unless what is not catalogued is said to have a page. */
        boolean linkedOnlyWhenCatalogued() {
            return url == null || id != null;
        }

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .namedValue(label, "label")
                    .namedValue(scientificName, "scientificName")
                    .valueObject(says, "says")
                    .atLeast(records, 1, "records")
                    .valueObjectOrNull(invitation, "invitation")
                    .readModel(credit, "credit")
                    .isTrue(linkedOnlyWhenCatalogued(), "linkedOnlyWhenCatalogued");
        }
    }

    /** {@code clues} with {@code links}' links. A broken clue is counted at WARN and left out, so the others still show. */
    static CluesView of(Clues clues, AppLinks links) {
        MethodObserver methodObserver = observer.forMethod("of");
        methodObserver.arguments(i -> i
                .readModel(clues, "clues", only(Clues::focus, Clues::complete, Clues::noCluesUnlessComplete))
                .whenNotNull(clues, c -> c.notNull(clues.clues(), "clues.clues"))
                .notNull(links, "links"))
                .throwWhenInvalid();
        List<ClueView> whole = clues.clues().stream()
                .filter(methodObserver.validArguments(Level.WARN, (i, clue) -> i.readModel(clue, "clue")))
                .map(clue -> new ClueView(slug(clue.kind()), clue.prompt(), answer(clue.answer(), links)))
                .toList();
        return new CluesView(NamedValues.value(clues.focus()), whole, clues.complete());
    }

    private static ClueAnswerView answer(ClueAnswer answer, AppLinks links) {
        EntityRef ref = answer.ref();
        return new ClueAnswerView(
                ref == null ? null : RelationshipNode.idOf(ref),
                ref == null ? null : links.linkFor(ref),
                answer.focusable(), answer.label(), answer.scientificName(), answer.says(), answer.records(),
                answer.invitation(), answer.credit());
    }

    /** True unless records that could not be read are said to have given clues. */
    private boolean noCluesUnlessComplete() {
        return complete || clues.isEmpty();
    }

    private static String slug(ClueKind kind) {
        return kind.name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notBlank(focus, "focus")
                .observableCollection(clues, "clues")
                .isTrue(noCluesUnlessComplete(), "noCluesUnlessComplete");
    }
}
