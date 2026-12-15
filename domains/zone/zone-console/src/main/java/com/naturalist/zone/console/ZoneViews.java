package com.naturalist.zone.console;

import com.naturalist.zone.ZoneSharing;
import com.naturalist.zone.ZoneType;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.List;

/** What the zone templates show: plain strings, never a domain type. */
public final class ZoneViews {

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
    public record NewForm(String name, String type, String then, List<String> errors, List<Choice> types) {
    }

    /**
     * A zone's page. The controls are shown only when {@code owned}. {@code nameField} is what the rename box
     * holds: the zone's name, or what the owner typed when it was refused.
     */
    public record ZonePage(String id, String name, String typeLabel, String sharingLabel, String owner, boolean owned,
                           String nameField, List<Choice> types, List<Choice> sharings, List<String> errors) {
    }

    public static String typeLabel(ZoneType type) {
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

    public static String sharingLabel(ZoneSharing sharing) {
        return switch (sharing) {
            case PRIVATE -> "Just me";
            case EVERYONE -> "Everyone";
        };
    }

    public static List<Choice> typeChoices(@Nullable ZoneType selected) {
        return Arrays.stream(ZoneType.values())
                .map(type -> new Choice(type.name(), typeLabel(type), type == selected))
                .toList();
    }

    public static List<Choice> sharingChoices(@Nullable ZoneSharing selected) {
        return Arrays.stream(ZoneSharing.values())
                .map(sharing -> new Choice(sharing.name(), sharingLabel(sharing), sharing == selected))
                .toList();
    }
}
