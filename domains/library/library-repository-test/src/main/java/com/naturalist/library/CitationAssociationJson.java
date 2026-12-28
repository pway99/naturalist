package com.naturalist.library;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.naturalist.authority.CitationName;
import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observable;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * On-disk shape of {@link CitationAssociation} in
 * {@code library/citation-associations.json}.
 *
 * <p>The entity's {@link EntityRef} subject pairs a
 * {@link com.naturalist.catalog.DomainId} — an open interface — with an abstract
 * {@link com.naturalist.ddd.EntityName}. Jackson can round-trip neither on its
 * own, which is why this catalog needs a hand-written DTO where every other
 * catalog serializes its entity directly. The DTO flattens the pair into
 * {@code subjectDomain} / {@code subjectRank} / {@code subjectName}.
 *
 * <h2>Why both directions take a resolver</h2>
 * Flattening and rebuilding the pair needs the owning domain's factory, and the
 * rank discriminator is encoded in the concrete {@code EntityName} subtype — so
 * neither direction can be done generically. This DTO therefore names no domain
 * at all: it delegates both to an {@link EntityRefResolver}, the same port the
 * {@code library-repository-rdbms} adapter is handed at the composition root.
 *
 * <p>It used to resolve the pair inline, with a {@code case "insects"} switch and
 * an {@code instanceof InsectRankName} check. That duplicated
 * {@code InsectsEntityRefResolver} branch for branch, and it made the catalog
 * file insects-only — a plant or chemistry subject threw
 * {@code IllegalArgumentException} from inside library's own serialization.
 * Adding a second subject domain is now a different resolver rather than an
 * edit here.
 *
 * <p>Both directions are declared here so
 * {@link CitationAssociationTestEntitySource} can register this shape as its
 * flush form via {@code TestEntitySource.writable(...)} — without that, console-
 * driven inserts round-trip to a shape the loader cannot read back.
 *
 * <p>Like a Dbo, it is a row: {@link #toEntity} observes it at WARN against {@link #invariants()}
 * and maps it permissively, so a bad catalog line is counted and handed on for the source to
 * refuse; {@link #fromEntity} observes the entity it was given.
 */
record CitationAssociationJson(
        String id,
        String citationName,
        String subjectDomain,
        String subjectRank,
        String subjectName,
        @Nullable String note
) implements Observable {

    private static final Observer observer = Observer.forClass(CitationAssociationJson.class);

    private static final ObjectMapper MAPPER = new ObjectMapper();

    static List<CitationAssociation> parseAll(String json, EntityRefResolver resolver) {
        MethodObserver methodObserver = observer.forMethod("parseAll");
        methodObserver.arguments(i -> i
                .notNull(json, "json")
                .notNull(resolver, "resolver"))
                .throwWhenInvalid();
        try {
            List<CitationAssociationJson> dtos =
                    MAPPER.readValue(json, new TypeReference<>() {
                    });
            // a file holding "null" reads as no list: the catalog cannot be loaded at all
            methodObserver.arguments(i -> i
                    .notNull(dtos, "json"))
                    .throwWhenInvalid();
            List<CitationAssociation> entities = new ArrayList<>(dtos.size());
            for (CitationAssociationJson dto : dtos) {
                // a null line is counted and left out; the rest of the catalog still loads
                if (methodObserver.state(i -> i
                        .notNull(dto, "dto"))
                        .observe(Level.WARN)
                        .isNotValid()) {
                    continue;
                }
                entities.add(dto.toEntity(resolver));
            }
            return entities;
        } catch (IOException e) {
            methodObserver.noticeError("jsonParse", e, Handling.WRAPPED);
            throw new UncheckedIOException(
                    "Failed to parse citation associations", e);
        }
    }

    static CitationAssociationJson fromEntity(CitationAssociation association,
                                              EntityRefResolver resolver) {
        observer.arguments("fromEntity", i -> i
                .namedEntity(association, "association")
                .notNull(resolver, "resolver"))
                .throwWhenInvalid();
        EntityRef subject = association.subject();
        return new CitationAssociationJson(
                NamedValues.value(association.id()).toString(),
                NamedValues.value(association.citationName()),
                subject.domain().value(),
                resolver.rankOf(subject),
                NamedValues.value(subject.name()),
                association.note());
    }

    CitationAssociation toEntity(EntityRefResolver resolver) {
        MethodObserver methodObserver = observer.forMethod("toEntity");
        methodObserver.arguments(i -> i
                .notNull(resolver, "resolver"))
                .throwWhenInvalid();
        methodObserver.state(i -> i
                .observable(this, "row"))
                .observe(Level.WARN);
        return new CitationAssociation(
                // text that is not a UUID reads as null: the association is invalid and the source refuses it
                NamedValues.read(CitationAssociationId.class, id),
                CitationName.of(citationName),
                // a blank subject column reads as no subject: the association is invalid and the source refuses it
                hasSubjectColumns() ? resolver.resolve(subjectDomain, subjectRank, subjectName) : null,
                note);
    }

    private boolean hasSubjectColumns() {
        return subjectDomain != null && !subjectDomain.isBlank()
                && subjectRank != null && !subjectRank.isBlank()
                && subjectName != null && !subjectName.isBlank();
    }

    /**
     * Whether {@code id} reads as a {@link CitationAssociationId}, the way {@link #toEntity} reads it.
     * True when it is null, which {@code notBlank} counts.
     */
    private boolean idIsUuid() {
        return id == null || NamedValues.read(CitationAssociationId.class, id) != null;
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notBlank(id, "id")
                .isTrue(idIsUuid(), "idIsUuid")
                .kebabFormat(citationName, "citationName")
                // CitationName.maxLength()
                .maxLength(citationName, 200, "citationName")
                .kebabFormat(subjectDomain, "subjectDomain")
                .notBlank(subjectRank, "subjectRank")
                .kebabFormat(subjectName, "subjectName");
    }
}
