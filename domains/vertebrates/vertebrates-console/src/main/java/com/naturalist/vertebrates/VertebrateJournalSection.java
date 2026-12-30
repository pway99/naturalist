package com.naturalist.vertebrates;

import com.naturalist.catalog.EntityRef;
import com.naturalist.data.Page;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.journal.JournalSettings;
import com.naturalist.ecology.journal.PhotoShare;
import com.naturalist.ecology.journal.ShareStatus;
import com.naturalist.ecology.journal.Sighting;
import com.naturalist.ecology.journal.SightingPhoto;
import com.naturalist.observability.Observer;

import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

import static com.naturalist.observability.Rules.only;

/**
 * The private section of a rank page, "Your journal (only you see this)": one page of the signed-in naturalist's own
 * sightings with exactly this rank as a participant, newest first, and the photos of them tagged with it. Each sighting
 * and photo links into the owner-only journal. {@code pageUrl} is the rank page the pager and the share form link back
 * to; {@code subject} is this rank, the organism a photo here is shared for.
 */
public record VertebrateJournalSection(Page<Sighting> sightings, List<SightingPhoto> photos, String pageUrl,
                                       EntityRef subject) {

    private static final Observer observer = Observer.forClass(VertebrateJournalSection.class);

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);

    /** The photos of the sighting that show this rank, in the order they were read. */
    public List<SightingPhoto> photosOf(Sighting sighting) {
        observer.arguments("photosOf", i -> i.namedEntity(sighting, "sighting", only(Sighting::id))).throwWhenInvalid();
        return photos.stream().filter(photo -> photo.sightingId().equals(sighting.id())).toList();
    }

    /** The day the sighting was made, in the garden's time zone: {@code 14 Dec 2026}. */
    public String day(Sighting sighting) {
        observer.arguments("day", i -> i.namedEntity(sighting, "sighting", only(Sighting::observedOn))).throwWhenInvalid();
        return DAY.format(sighting.observedOn().atZone(JournalSettings.GARDEN));
    }

    /** The sighting's page in the journal. */
    public String href(Sighting sighting) {
        observer.arguments("href", i -> i.namedEntity(sighting, "sighting", only(Sighting::id))).throwWhenInvalid();
        return "/journal/sightings/" + NamedValues.value(sighting.id());
    }

    /** The photo itself, served by the photos domain to its owner alone. */
    public String photoHref(SightingPhoto photo) {
        observer.arguments("photoHref", i -> i.namedEntity(photo, "photo", only(SightingPhoto::photo))).throwWhenInvalid();
        return "/photos/" + NamedValues.value(photo.photo());
    }

    /** The photo's tile, served by the photos domain to its owner alone. */
    public String tileHref(SightingPhoto photo) {
        observer.arguments("tileHref", i -> i.namedEntity(photo, "photo", only(SightingPhoto::photo))).throwWhenInvalid();
        return photoHref(photo) + "/tile";
    }

    /** Where the share form posts: the journal's share of this photo. */
    public String shareAction(SightingPhoto photo) {
        observer.arguments("shareAction", i -> i.namedEntity(photo, "photo", only(SightingPhoto::id))).throwWhenInvalid();
        return "/journal/photos/" + NamedValues.value(photo.id()) + "/share";
    }

    /** This rank as the share form posts it, {@code domain|RANK|name}, the journal's encoding of a participant. */
    public String shareSubject() {
        observer.state("shareSubject", s -> s
                .valueObject(subject, "subject")
                .isTrue(subject != null && subject.name() instanceof VertebrateRankName, "subjectIsVertebrateRank"))
                .throwWhenInvalid();
        return subject.domain().value() + "|" + ((VertebrateRankName) subject.name()).rank().name() + "|"
                + NamedValues.value(subject.name());
    }

    /** Whether the photo may be shared on this page now: it is private, or a reviewer returned it. */
    public boolean canShare(SightingPhoto photo) {
        observer.arguments("canShare", i -> i.namedEntity(photo, "photo", only(SightingPhoto::share))).throwWhenInvalid();
        PhotoShare share = photo.share();
        return share == null || share.status() == ShareStatus.RETURNED;
    }

    /**
     * Where the photo's share stands, in the words the page shows: {@code Submitted for review} or {@code Shared} when
     * it is for this rank, {@code Returned: <note>} whatever it was for; empty while private or shared for another.
     */
    public String shareStatus(SightingPhoto photo) {
        observer.arguments("shareStatus", i -> i.namedEntity(photo, "photo", only(SightingPhoto::share))).throwWhenInvalid();
        PhotoShare share = photo.share();
        if (share == null) {
            return "";
        }
        return switch (share.status()) {
            case SUBMITTED -> share.subject().equals(subject) ? "Submitted for review" : "";
            case SHARED -> share.subject().equals(subject) ? "Shared" : "";
            case RETURNED -> "Returned: " + share.note();
        };
    }
}
