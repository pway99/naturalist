package com.naturalist.identification.console;

import org.jspecify.annotations.Nullable;

/**
 * What the move-photo page draws and its organism search answers: plain strings, already worded. Every record is public
 * because the compiled templates live in another package.
 */
public interface RankPhotoViews {

    /**
     * The form that moves a photo.
     *
     * @param photo    the photo's id, for its image
     * @param action   where the form posts: the page's own address
     * @param organism the organism the photo is on now
     * @param backHref that organism's page
     * @param refusal  why the last move was refused; empty when none was
     * @param to       the chosen organism as {@code domain|rank|name}; empty when none is
     * @param toLabel  what the search box shows: its name, or what was typed when none is chosen
     * @param links    the EOL page and other links as typed
     * @param sighting what is said of the sighting, or null when the photo has no observation
     */
    record MoveForm(String photo, String action, String organism, String backHref, String refusal, String to,
                    String toLabel, String links, @Nullable SightingFields sighting) {
    }

    /**
     * The fields about the photo's sighting: what is typed, and the old place and notes shown beside them, empty when
     * the old observation records none.
     */
    record SightingFields(String seenOn, String where, String notes, String oldWhere, String oldNotes) {
    }

    /** One organism the search offers; {@code value} is what the form posts back. */
    record OrganismChoice(String domain, String rank, String name, String label, String value) {
    }
}
