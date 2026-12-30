package com.naturalist.ecology.console;

import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * What the journal's templates draw: plain strings and lists, already worded, so no template reads a domain record.
 * Every record is public because the compiled templates live in another package.
 */
public interface JournalViews {

    /** One line of the dated list on {@code /journal}. */
    record Row(String kind, String when, String title, String detail, String href) {
    }

    /**
     * One page of {@code /journal}: the merged, newest-first rows, and the paging around them. {@code olderHref} is
     * the link to the next older page, empty on the last one; {@code hasNewer} says this is not the newest page.
     * {@code submitted} is the notice shown once an identification was just submitted, empty otherwise, and
     * {@code pending} the naturalist's identification requests, newest first, shown above the rows.
     */
    record JournalPage(List<Row> rows, boolean hasNewer, String olderHref, String submitted,
                       List<PendingRow> pending) {

        public boolean hasOlder() {
            return !olderHref.isEmpty();
        }
    }

    /** One identification request above the journal's rows: its line, worded, and its page. */
    record PendingRow(String text, String href) {
    }

    /**
     * One identification request's page. {@code status} is its line as {@code /journal} words it, {@code sentence}
     * the longer reason a settled one gives (empty while waiting), {@code answer} the model's words when it answered,
     * {@code tileHref} its photo's tile (empty once the photo is gone). {@code settled} offers Try again, whose target
     * field holds {@code target}; a new photo is offered with it, and {@code needsPhoto} requires one. {@code errors} are a refused
     * Try again's, {@code notices} the rate limit's.
     */
    record RequestPage(String target, String status, String sentence, @Nullable ModelAnswer answer, String tileHref,
                       boolean settled, boolean needsPhoto, String retryAction, String discardAction,
                       List<String> errors, List<String> notices) {
    }

    /** The conditions box of an entry: either lines, or the single "No conditions recorded". */
    /**
     * {@code soilTemperatureLabel} is the visible wording ("soil temperature at 10 in"), {@code soilTemperature}
     * the reading under it ("29.3 °C").
     */
    record ConditionsBox(String soilProfile, String soilTemperatureLabel, String soilTemperature,
                         String soilTemperatureNote) {

        public boolean recorded() {
            return soilProfile != null || soilTemperature != null;
        }
    }

    /** A participant as an entry page shows it. */
    record ParticipantLine(String label, String count, String stage, String patternHref) {
    }

    /** A sentence between two participants of a sighting ("honey bee collecting nectar from borage"). */
    record InteractionLine(String subject, String kind, String object) {
    }

    /** One "Who's in it" checkbox: the posted {@code domain|rank|name}, the participant's label, whether the photo shows it. */
    record TagChoice(String value, String label, boolean checked) {
    }

    /** One organism a photo may be shared for: the posted {@code domain|rank|name} and the organism's label. */
    record ShareChoice(String value, String label) {
    }

    /**
     * A photo of a sighting, with the form that says which participants it shows, where its share stands
     * ({@code shareStatus}, empty while private) and the organisms it may be shared for now (empty while it is under
     * review or shared).
     */
    record PhotoTile(String photoHref, String tileHref, String removeAction, String tagAction,
                     List<TagChoice> tags, String shareAction, String shareStatus, List<ShareChoice> shareChoices) {
    }

    /** A participant of a sighting with the photos that show it. */
    record SightingParticipant(ParticipantLine line, List<PhotoTile> photos, @Nullable String from,
                               List<CorrectChoice> ancestors) {
    }

    /**
     * An organism a participant's identification may be corrected to, offered as one button: {@code value} is the posted
     * {@code domain|rank|name}, {@code label} its name and rank ("apis (genus)").
     */
    record CorrectChoice(String value, String label) {
    }

    /** A link from an entry to a story or to an entry a story draws on. */
    record Link(String label, String href) {
    }

    /** A sighting's page. */
    record SightingPage(String id, String when, List<SightingParticipant> participants,
                        List<InteractionLine> interactions, String place, String notes, ConditionsBox conditions,
                        List<PhotoTile> photos, List<Link> stories, String error) {
    }

    /** A stakeout's page; {@code target} is the watched organism, null for a watched zone. */
    record StakeoutPage(String id, String when, String duration, @Nullable ParticipantLine target,
                        List<ParticipantLine> found,
                        String place, String notes, ConditionsBox conditions, List<Link> stories) {
    }

    /** A story's page. */
    record StoryPage(String id, String title, String writtenOn, String body, List<Link> sightings,
                     List<Link> stakeouts) {
    }

    /**
     * One participant row of a form, as posted: the encoded reference, its label, count and stage, and how the row
     * names its organism, {@link #SEARCH} (the catalogue picker) or {@link #IDENTIFY} (from a photo, so it has no
     * reference yet).
     */
    record ParticipantRow(String ref, String label, String count, String stage, String mode) {

        /** The row names its organism by searching the catalogue. */
        public static final String SEARCH = "search";
        /** The row names its organism by identifying it from a photo. */
        public static final String IDENTIFY = "identify";

        /** A row that searches the catalogue. */
        ParticipantRow(String ref, String label, String count, String stage) {
            this(ref, label, count, stage, SEARCH);
        }

        public boolean identifying() {
            return IDENTIFY.equals(mode);
        }
    }

    /** One interaction row of a form, as posted. */
    record InteractionRow(String subject, String kind, String object) {
    }

    /** One found row of a stakeout form, as posted. */
    record FoundRow(String ref, String label, String kind, String count) {
    }

    /** A choice of interaction kind. */
    record KindChoice(String value, String label) {
    }

    /** One zone the garden has. */
    record Choice(String value, String label) {
    }

    /** One sub-zone the garden has, with the label of the zone it is in (empty when the garden does not list it). */
    record SubZoneChoice(String value, String label, String zone) {
    }

    /**
     * What the zone and sub-zone selects offer, with the values chosen. {@code available} is false when the garden
     * has no zones, and the form says so instead of offering the selects. {@code addZone} is true on a new entry's
     * form only: the way to add a zone leads to a new form, so an edit form does not offer it.
     * {@code unreadable} says the zones could not be read, so none offered does not mean the garden has none.
     */
    record PlaceChoices(boolean available, String zone, String subZone, List<Choice> zones,
                        List<SubZoneChoice> subZones, boolean addZone,
                        boolean unreadable) {
    }

    /**
     * The sighting form, blank or as posted; {@code photos} is true on the new form only, which takes photos.
     * {@code canIdentify} offers each participant row the choice to identify from a photo: the naturalist holds
     * VISION and, on the edit form, the sighting has no identification yet. {@code identifyTarget} is what the
     * identify row asked to identify.
     */
    record SightingForm(String action, String heading, String cancelHref, String observedOn,
                        List<ParticipantRow> participants, List<InteractionRow> interactions, PlaceChoices places,
                        String notes, List<KindChoice> kinds, List<String> errors, boolean photos,
                        boolean canIdentify, String identifyTarget) {

        /** A row identifies from a photo, so the save takes no other photos and the form turns that field off. */
        public boolean identifying() {
            return canIdentify && participants.stream().anyMatch(ParticipantRow::identifying);
        }
    }

    /**
     * The model's reply for an identification that was not kept, in the model's own words: the name it proposed
     * ({@code commonName}, {@code scientificName}), its note and what it saw ({@code evidence}), any of them absent.
     */
    record ModelAnswer(@Nullable String commonName, @Nullable String scientificName, @Nullable String modelNote,
                       @Nullable String evidence) {
    }

    /** The stakeout form, blank or as posted. */
    record StakeoutForm(String action, String heading, String cancelHref, String startedOn, String minutes,
                        ParticipantRow target, List<FoundRow> found, PlaceChoices places, String notes,
                        List<KindChoice> kinds, List<String> errors) {
    }

    /**
     * One "What you saw" row of the zone stakeout form: the words, the picked organism's reference, the text of its
     * search box, where, and how many.
     */
    record SpottedRow(String words, String ref, String name, String where, String count) {

        /** A row nothing has been said in. */
        public static final SpottedRow BLANK = new SpottedRow("", "", "", "", "");
    }

    /** The zone stakeout form, blank or as posted. */
    record ZoneStakeoutView(String action, String heading, String cancelHref, String startedOn, String minutes,
                            List<SpottedRow> spotted, PlaceChoices places, String notes, List<Choice> wheres,
                            List<String> errors) {
    }

    /** One entry a story may link, with whether it does. */
    record LinkChoice(String id, String label, boolean linked) {
    }

    /** The story form, blank or as posted. */
    record StoryForm(String action, String heading, String cancelHref, String title, String body,
                     List<LinkChoice> sightings, List<LinkChoice> stakeouts, List<String> errors) {
    }

    /** A group of sightings sharing one condition. */
    record GroupLine(String label, int count, List<Link> entries) {
    }

    /** A rate of finds while watching. */
    record RateLine(String label, String rate, String watched, List<Link> entries) {
    }

    /**
     * The pattern page. {@code entries} counts the entries behind it and {@code behind} links them, titled, newest
     * first. {@code visitors} says the rates are visitors to the watched organism (one participant), not finds of
     * one kind.
     */
    record PatternPage(String subject, boolean enough, int entries, String firstSeen, String lastSeen,
                       List<GroupLine> bySoil, List<GroupLine> bySoilTemperature, List<RateLine> stakeoutRates,
                       List<Link> behind, boolean visitors) {
    }

    /** One entry of the participant picker's JSON. */
    record ParticipantChoice(String domain, String rank, String name, String label, String value) {
    }

    /**
     * One photo of the review queue ({@code /admin/photo-reviews}): its id (the image route and the forms address it by
     * it), the organism it is submitted for, the naturalist, when, the model's identification when the sighting has one
     * (empty strings when not), and search links for the organism's name. Nothing of the sighting's place or notes.
     */
    record ReviewRow(String id, String subject, String naturalist, String submittedOn, String confidence,
                     String evidence, List<Link> searches) {

        public boolean identified() {
            return !evidence.isEmpty();
        }
    }
}
