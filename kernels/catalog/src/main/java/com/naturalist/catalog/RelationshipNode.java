package com.naturalist.catalog;

import com.naturalist.ddd.NamedValues;
import com.naturalist.ddd.ReadModel;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Observer;
import com.naturalist.photos.PhotoId;
import com.naturalist.taxonomy.ScientificName;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/**
 * One entry of a {@link RelationshipView}, as a reader sees it: what it is called, what kind it is in words, whether
 * a domain describes it, and whether the graph can centre on it.
 *
 * @param id             {@code domain/slug}, the id {@code ?focus=} takes
 * @param kind           what sort of thing it is, or null when neither a domain nor the entry's own domain gives one
 * @param kindLabel      the kind in words, as a legend and a card name it
 * @param label          the entry's name; for an entry no domain describes, its slug read as words
 * @param scientificName null when the entry has none
 * @param description    null when the entry is unknown or carries none
 * @param known          whether a domain describes the entry
 * @param focusable      whether the graph may centre on the entry
 * @param url            the entry's detail page, or null when no linker has one
 * @param photo          a photo of the entry, served at {@code /photos/{photo}} and its tile at
 *                       {@code /photos/{photo}/tile}, or null when it has none
 * @param sightingUrl    where a naturalist records seeing the entry, or null when it cannot be recorded (it is no
 *                       organism, or the form cannot take it)
 */
public record RelationshipNode(String id, @Nullable EntityKind kind, String kindLabel, DisplayName label,
                               @Nullable ScientificName scientificName, @Nullable Description description, boolean known,
                               boolean focusable, @Nullable String url, @Nullable PhotoId photo,
                               @Nullable String sightingUrl) implements ReadModel {

    private static final Observer observer = Observer.forClass(RelationshipNode.class);

    /** The node for {@code ref}: as its domain describes it, or read from its slug when no domain does. */
    public static RelationshipNode of(EntityRef ref, @Nullable NodeSummary summary, EntityRefLinker linker,
                                      SightingLinker sightings) {
        observer.arguments("of", i -> i
                .valueObject(ref, "ref")
                .valueObjectOrNull(summary, "summary")
                .notNull(linker, "linker")
                .notNull(sightings, "sightings"))
                .throwWhenInvalid();
        if (summary == null) {
            // not catalogued yet, and still somewhere to go: an entry of a domain that names its uncatalogued species
            // or compounds can be the focus, drawn from the links that reach it
            EntityKind kind = ref.domain().naturalKind();
            DisplayName label = DisplayName.ofSlug(ref.displayLabel());
            return new RelationshipNode(idOf(ref), kind, kindLabel(kind), label, null, null,
                    false, kind != null, null, null, sightings.linkFor(ref, label, false));
        }
        return new RelationshipNode(idOf(ref), summary.kind(), kindLabel(summary.kind()), summary.label(),
                summary.scientificName(), summary.description(), true, Boolean.TRUE.equals(summary.focusable()),
                linker.linkFor(ref), summary.photo(), sightings.linkFor(ref, summary.label(), true));
    }

    /** {@code domain/slug}, the id a node carries and {@code ?focus=} takes. */
    public static String idOf(EntityRef ref) {
        observer.arguments("idOf", i -> i.valueObject(ref, "ref")).throwWhenInvalid();
        return ref.domain().value() + "/" + NamedValues.value(ref.name());
    }

    /** A kind in words, as a legend and a card name it; an entry whose kind nobody gives is just an entry. */
    public static String kindLabel(@Nullable EntityKind kind) {
        return kind == null ? "Entry" : kind.words();
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notBlank(id, "id")
                .notBlank(kindLabel, "kindLabel")
                .namedValue(label, "label")
                .namedValueOrNull(scientificName, "scientificName")
                .valueObjectOrNull(description, "description")
                .entityIdOrNull(photo, "photo");
    }
}
