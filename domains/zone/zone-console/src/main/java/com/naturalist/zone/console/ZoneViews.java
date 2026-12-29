package com.naturalist.zone.console;

import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.zone.ZoneSharing;
import com.naturalist.zone.ZoneType;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.List;

/** What the zone templates show: plain strings, never a domain type. */
public final class ZoneViews {

    private static final Observer observer = Observer.forClass(ZoneViews.class);

    private ZoneViews() {
    }

    /** One option of a select or radio group. */
    public record Choice(String value, String label, boolean selected) {
    }

    /** One zone in a list. {@code owner} is the owner's public handle, empty for the viewer's own zones. */
    public record Row(String id, String name, String typeLabel, String sharingLabel, String owner) {
    }

    public record ListPage(List<Row> yours, List<Row> shared) {
    }

    /** The add form: what was typed, where to go next, and what to fix. */
    public record NewForm(String name, String type, String then, List<String> errors, List<Choice> types,
                          String takenOn, String today) {
    }

    /** One photo of the gallery: where to open it, its tile, and where to post its removal. */
    public record PhotoTile(String photoHref, String tileHref, String removeAction) {
    }

    /** Where the naturalist was going when some photos were skipped: a link to carry on. */
    public record Next(String href, String label) {
    }

    /** The photos taken on one day: {@code iso} for the date attribute, {@code label} for the eye. */
    public record Day(String iso, String label, List<PhotoTile> photos) {
    }

    /**
     * A zone's page. The controls are shown only when {@code owned}. {@code nameField} is what the rename box
     * holds: the zone's name, or what the owner typed when it was refused. {@code gallery} is newest day first;
     * {@code note} says how many photos were skipped; {@code takenOn} is what the upload form's date holds and
     * {@code today} its latest day; {@code next} is the link to carry on to,
     * when there is one.
     */
    public record ZonePage(String id, String name, String typeLabel, String sharingLabel, String owner, boolean owned,
                           String nameField, List<Choice> types, List<Choice> sharings, List<String> errors,
                           List<Day> gallery, String note, String takenOn, String today,
                           List<Next> next) {
    }

    /** The type in words; empty (counted at WARN) when there is none to word. */
    public static String typeLabel(@Nullable ZoneType type) {
        if (observer.arguments("typeLabel", i -> i
                .notNull(type, "type"))
                .observe(Level.WARN)
                .isNotValid()) {
            return "";
        }
        return switch (type) {
            case RAISED_BED -> "Raised bed";
            case IN_GROUND_BED -> "In-ground bed";
            case ORCHARD -> "Orchard";
            case APIARY -> "Apiary";
            case BORDER -> "Border";
            case CONTAINER -> "Container";
            case PROPERTY -> "Property";
        };
    }

    /** Who can see the zone, in words; empty (counted at WARN) when there is no sharing to word. */
    public static String sharingLabel(@Nullable ZoneSharing sharing) {
        if (observer.arguments("sharingLabel", i -> i
                .notNull(sharing, "sharing"))
                .observe(Level.WARN)
                .isNotValid()) {
            return "";
        }
        return switch (sharing) {
            case PRIVATE -> "Just me";
            case EVERYONE -> "Everyone";
        };
    }

    /** The types to choose from, before one is chosen. */
    public static List<Choice> typeChoices() {
        return typesWith(null);
    }

    /** The types to choose from, {@code selected} among them; a missing one is counted at WARN, and none is selected. */
    public static List<Choice> typeChoices(ZoneType selected) {
        return observer.arguments("typeChoices", i -> i
                .notNull(selected, "selected"))
                .observe(Level.WARN)
                .whenValid(() -> typesWith(selected))
                .otherwise(() -> typesWith(null));
    }

    /** Who can see the zone, {@code selected} among them; a missing one is counted at WARN, and none is selected. */
    public static List<Choice> sharingChoices(ZoneSharing selected) {
        return observer.arguments("sharingChoices", i -> i
                .notNull(selected, "selected"))
                .observe(Level.WARN)
                .whenValid(() -> sharingsWith(selected))
                .otherwise(() -> sharingsWith(null));
    }

    private static List<Choice> typesWith(@Nullable ZoneType selected) {
        return Arrays.stream(ZoneType.values())
                .map(type -> new Choice(type.name(), typeLabel(type), type == selected))
                .toList();
    }

    private static List<Choice> sharingsWith(@Nullable ZoneSharing selected) {
        return Arrays.stream(ZoneSharing.values())
                .map(sharing -> new Choice(sharing.name(), sharingLabel(sharing), sharing == selected))
                .toList();
    }
}
