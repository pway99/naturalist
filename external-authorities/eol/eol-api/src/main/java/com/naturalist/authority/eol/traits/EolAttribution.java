package com.naturalist.authority.eol.traits;

import com.naturalist.authority.AuthorityReference;
import com.naturalist.authority.CitationName;
import com.naturalist.authority.OnlineSource;
import com.naturalist.authority.eol.Eol;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ddd.ReadModel;
import com.naturalist.ddd.WebAddress;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * What a page shows under one trait record: where the fact comes from and under which licence. The source dataset
 * (title and partner) and its licence, the source's own link when it is a web address, EOL's page for the record,
 * and the reference texts the record's metadata lists, in the record's order.
 * <p>
 * {@link #citation()} gives the same attribution as a library {@code Citation}: an {@link OnlineSource} pointing at
 * EOL's record page, for a fact folded into a description.
 */
public record EolAttribution(
        EolTraitName trait,
        EolResourceName resource,
        String resourceTitle,
        @Nullable String partner,
        EolLicence licence,
        @Nullable WebAddress source,
        WebAddress record,
        List<String> references
) implements ReadModel {

    /** The metadata predicate whose value is a reference text. */
    public static final EolTermUri REFERENCE = EolTermUri.of("http://eol.org/schema/reference/referenceID");

    private static final Observer observer = Observer.forClass(EolAttribution.class);

    public EolAttribution {
        references = references == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(references));
    }

    /**
     * The attribution of {@code trait}, whose resource is {@code resource}. {@code metadata} holds the record's
     * metadata by name; names missing from it are skipped, so a caller may pass the metadata of several records.
     */
    public static EolAttribution of(EolTrait trait, EolResource resource, Map<EolMetadataName, EolTraitMetadata> metadata) {
        observer.arguments("of", i -> i
                .notNull(trait, "trait")
                .notNull(resource, "resource")
                .notNull(metadata, "metadata"))
                .throwWhenInvalid();
        List<String> references = new ArrayList<>();
        for (EolMetadataName name : trait.metadata()) {
            EolTraitMetadata found = metadata.get(name);
            if (found != null && REFERENCE.equals(found.predicate())
                    && found.value() instanceof EolTraitValue.Literal(String text)) {
                references.add(text);
            }
        }
        return new EolAttribution(trait.name(), resource.name(), resource.title(), resource.partner(),
                resource.licence(), sourceLink(trait.source()), recordLink(trait), references);
    }

    /** EOL's page for the record; null for a record with no valid name, which {@link #invariants()} then reports. */
    private static @Nullable WebAddress recordLink(EolTrait trait) {
        return trait.name() == null || !trait.name().isValid() ? null : Eol.recordLink(trait.traitPk());
    }

    /** The source as a link when it is a web address; free text (a citation, a note) gives none. */
    private static @Nullable WebAddress sourceLink(@Nullable String source) {
        if (source == null || !(source.startsWith("http://") || source.startsWith("https://"))) {
            return null;
        }
        WebAddress address = WebAddress.of(source);
        return address.isValid() ? address : null;
    }

    /**
     * This attribution as a library citation: an {@link OnlineSource} on EOL's record page, titled with the source
     * dataset and the record, by the dataset's partner. It carries no licence; {@code Citation} has none.
     */
    public OnlineSource citation() {
        observer.state("citation", s -> s
                .notNull(trait, "trait"))
                .throwWhenInvalid();
        return new OnlineSource(
                CitationName.of("eol-record-" + NamedValues.value(trait)),
                new AuthorityReference(Eol.SOURCE, record),
                resourceTitle + " (EOL TraitBank record " + trait.traitPk() + ")",
                partner,
                null,
                null);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityName(trait, "trait")
                .entityName(resource, "resource")
                .notBlank(resourceTitle, "resourceTitle")
                .namedValue(licence, "licence")
                .whenNotNull(source, w -> w.webAddress(source, "source"))
                .webAddress(record, "record")
                .noNullElements(references, "references");
    }
}
