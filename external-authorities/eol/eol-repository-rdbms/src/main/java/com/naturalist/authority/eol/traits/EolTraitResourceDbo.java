package com.naturalist.authority.eol.traits;

import com.naturalist.ddd.Enums;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ddd.WebAddress;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;

import java.util.function.Consumer;

/** Row of {@code eol_traits.resource}: a source dataset, keyed by EOL's own resource id. */
@DboSchema(table = "resource", primaryKey = "id", unique = {"slug"}, entity = EolResource.class)
final class EolTraitResourceDbo implements Dbo {
    Integer id;                // EOL's resource id, not generated
    String slug;               // the name, e.g. resource-499
    String title;
    String partner;
    String partnerHome;
    String description;
    Integer repositoryId;
    String zenodoRecord;
    String licence;
    String licenceOrigin;

    private static final Observer observer = Observer.forClass(EolTraitResourceDbo.class);

    static EolTraitResourceDbo from(EolResource r) {
        observer.arguments("from", i -> i
                .namedEntity(r, "r"))
                .throwWhenInvalid();
        EolTraitResourceDbo d = new EolTraitResourceDbo();
        d.id = r.resourceId();
        d.slug = NamedValues.value(r.name());
        d.title = r.title();
        d.partner = r.partner();
        d.partnerHome = NamedValues.value(r.partnerHome());
        d.description = r.description();
        d.repositoryId = r.repositoryId();
        d.zenodoRecord = r.zenodoRecord();
        d.licence = NamedValues.value(r.licence());
        d.licenceOrigin = r.licenceOrigin().name();
        return d;
    }

    EolResource toEntity() {
        observer.state("toEntity", s -> s.observable(this, "row")).observe(Level.WARN);
        return new EolResource(
                EolResourceName.of(slug),
                id,
                title,
                partner,
                partnerHome == null ? null : WebAddress.of(partnerHome),
                description,
                repositoryId,
                zenodoRecord,
                licence == null ? null : EolLicence.of(licence),
                Enums.named(EolLicence.Origin.class, licenceOrigin));
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .atLeast(id, 1, "id")
                .kebabFormat(slug, "slug")
                .maxLength(slug, 24, "slug")
                .notBlank(title, "title")
                .notBlank(licence, "licence")
                .maxLength(licence, EolLicence.MAX_LENGTH, "licence")
                .maxLength(zenodoRecord, 16, "zenodoRecord")
                .notBlank(licenceOrigin, "licenceOrigin")
                .enumValue(licenceOrigin, EolLicence.Origin.class, "licenceOrigin");
    }
}
