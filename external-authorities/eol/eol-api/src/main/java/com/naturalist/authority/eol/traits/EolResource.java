package com.naturalist.authority.eol.traits;

import com.naturalist.authority.eol.hierarchy.PublishedRelease;
import com.naturalist.ddd.NamedEntity;
import com.naturalist.ddd.WebAddress;
import com.naturalist.observability.Constraints;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/**
 * A source dataset TraitBank records come from. {@code title} is EOL's name for the resource; {@code partner} and
 * {@code partnerHome} the organisation that publishes it; {@code zenodoRecord} the resource's own Zenodo record.
 * {@code licence} is the dataset's own, and {@code licenceOrigin} says where it came from: {@code NONE} exactly
 * when the licence is {@code unknown}.
 */
public record EolResource(
        EolResourceName name,
        Integer resourceId,
        String title,
        @Nullable String partner,
        @Nullable WebAddress partnerHome,
        @Nullable String description,
        @Nullable Integer repositoryId,
        @Nullable String zenodoRecord,
        EolLicence licence,
        EolLicence.Origin licenceOrigin
) implements NamedEntity<EolResourceName> {

    /** True when the name is the one {@link EolResourceName#forResourceId} gives the resource id. */
    boolean nameMatchesResourceId() {
        return name != null && resourceId != null && resourceId >= 1
                && name.equals(EolResourceName.forResourceId(resourceId));
    }

    /** True when the origin is {@code NONE} exactly when the licence is {@code unknown}. */
    boolean licenceOriginMatchesLicence() {
        return licenceOrigin != null && (licenceOrigin == EolLicence.Origin.NONE) == EolLicence.UNKNOWN.equals(licence);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityName(name, "name")
                .atLeast(resourceId, 1, "resourceId")
                .isTrue(nameMatchesResourceId(), "nameMatchesResourceId")
                .notBlank(title, "title")
                .whenNotNull(partnerHome, w -> w.webAddress(partnerHome, "partnerHome"))
                .atLeastOrNull(repositoryId, 1, "repositoryId")
                .isTrue(zenodoRecord == null || PublishedRelease.isRecordId(zenodoRecord), "zenodoRecord")
                .namedValue(licence, "licence")
                .notNull(licenceOrigin, "licenceOrigin")
                .isTrue(licenceOriginMatchesLicence(), "licenceOriginMatchesLicence");
    }
}
