package com.naturalist.ecology.console;

import java.util.List;

/**
 * What the zone network's templates draw: plain strings and lists, already worded. Every record is public because
 * the compiled templates live in another package.
 */
public interface ZoneNetworkViews {

    /**
     * A zone's network page.
     *
     * @param json          the drawing's data for {@code zone-network.js}, safe inside a script element; empty when
     *                      the board has no plant or visitor on it ({@link ZoneNetwork#drawable()}) or it could not be
     *                      written
     * @param pairs         every pair the network knows, as text links: seen pairs first, then the catalogue's
     * @param total         the plants and visitors seen here
     * @param showAllHref   the link that draws every plant and visitor; empty when the board already shows them all
     * @param newSightingHref the sighting form, opened on this zone
     */
    record NetworkPage(String zone, String zoneName, String zoneHref, String json, List<PairLine> pairs,
                       List<ZoneNetwork.Node> plants, List<ZoneNetwork.Node> visitors,
                       List<ZoneNetwork.Node> notSeenHereYet, List<ZoneNetwork.Node> alsoSuggested,
                       List<ZoneNetwork.Node> alsoRecorded, Integer total, String showAllHref,
                       String newSightingHref) {

        /**
         * The page draws the board, with its toggle and legend: there is data to draw. Otherwise it shows the text
         * lists alone (only "also recorded" participants, say).
         */
        public boolean drawn() {
            return !json.isEmpty();
        }

        /** Nothing recorded here by the viewer: the page invites a first sighting instead. */
        public boolean empty() {
            return plants.isEmpty() && visitors.isEmpty() && alsoRecorded.isEmpty();
        }
    }

    /**
     * One pair in the text list.
     *
     * @param seen   from the viewer's sightings; otherwise a catalogue line
     * @param phrase "seen together in 2 sightings" for a seen pair, the catalogue's label for a catalogue line
     * @param kinds  for a seen pair, each kind with its sightings ("collecting nectar from 1"); empty otherwise
     * @param note   "inherited from Syrphidae" for an inherited catalogue line; empty otherwise
     * @param href   the why panel for the pair
     */
    record PairLine(String first, String second, boolean seen, String phrase, String kinds, String note,
                    String href) {
    }

    /**
     * The why panel of one pair.
     *
     * @param kinds        each interaction kind recorded between them here, with its sightings, most first
     * @param sightings    one page of the viewer's sightings behind the pair, newest first, each by its date
     * @param newerHref    the newer page of sightings; empty on the first
     * @param olderHref    the older page of sightings; empty on the last
     * @param catalogue    what the catalogue says links them
     */
    record PairPage(String zoneName, String networkHref, String first, String second, List<KindCount> kinds,
                    List<JournalViews.Link> sightings, String newerHref, String olderHref,
                    List<CatalogueLine> catalogue) {
    }

    /** An interaction kind's phrase and the sightings that recorded it. */
    record KindCount(String kind, Integer sightings) {
    }

    /**
     * A catalogue link between the pair.
     *
     * @param why       its why at the "Relationships" depth; empty when the catalogue gives none
     * @param inherited the genus or family it comes from; empty when the entry owns it
     */
    record CatalogueLine(String from, String label, String to, String why, String inherited) {
    }
}
