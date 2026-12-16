package com.naturalist.arachnids;

import com.naturalist.data.Page;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.journal.JournalSettings;
import com.naturalist.ecology.journal.Sighting;
import com.naturalist.ecology.journal.SightingPhoto;
import com.naturalist.observability.Observer;

import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * The private section of a rank page, "Your journal (only you see this)": one page of the signed-in naturalist's own
 * sightings with exactly this rank as a participant, newest first, and the photos of them tagged with it. Each sighting
 * and photo links into the owner-only journal. {@code pageUrl} is the rank page the pager links back to.
 */
public record ArachnidJournalSection(Page<Sighting> sightings, List<SightingPhoto> photos, String pageUrl) {

    private static final Observer observer = Observer.forClass(ArachnidJournalSection.class);

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);

    /** The photos of the sighting that show this rank, in the order they were read. */
    public List<SightingPhoto> photosOf(Sighting sighting) {
        observer.arguments("photosOf", i -> i.notNull(sighting, "sighting")).throwWhenInvalid();
        return photos.stream().filter(photo -> photo.sightingId().equals(sighting.id())).toList();
    }

    /** The day the sighting was made, in the garden's time zone: {@code 14 Dec 2026}. */
    public String day(Sighting sighting) {
        observer.arguments("day", i -> i.notNull(sighting, "sighting")).throwWhenInvalid();
        return DAY.format(sighting.observedOn().atZone(JournalSettings.GARDEN));
    }

    /** The sighting's page in the journal. */
    public String href(Sighting sighting) {
        observer.arguments("href", i -> i.notNull(sighting, "sighting")).throwWhenInvalid();
        return "/journal/sightings/" + NamedValues.value(sighting.id());
    }

    /** The photo's page in the journal. */
    public String photoHref(SightingPhoto photo) {
        observer.arguments("photoHref", i -> i.notNull(photo, "photo")).throwWhenInvalid();
        return "/journal/sightings/" + NamedValues.value(photo.sightingId()) + "/photos/"
                + NamedValues.value(photo.id());
    }

    /** The photo's tile in the journal. */
    public String tileHref(SightingPhoto photo) {
        observer.arguments("tileHref", i -> i.notNull(photo, "photo")).throwWhenInvalid();
        return photoHref(photo) + "/tile";
    }
}
