package com.naturalist.ecology.journal;

import com.naturalist.ddd.Entity;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.StoryId;
import com.naturalist.ecology.StakeoutId;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * A naturalist's own account in plain text, linked to the sightings and stakeouts it draws on (all their own).
 * The body is one level of text, not a four-level description.
 */
public record Story(
        StoryId id,
        NaturalistName writtenBy,
        String title,
        String body,
        List<SightingId> sightings,
        List<StakeoutId> stakeouts,
        Instant writtenOn
) implements Entity<StoryId> {

    private static final Observer observer = Observer.forClass(Story.class);

    /** The longest title a story may carry. */
    public static final int MAX_TITLE_LENGTH = 120;

    /** The longest body a story may carry. */
    public static final int MAX_BODY_LENGTH = 10000;

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityId(id, "id")
                .identifier(writtenBy, "writtenBy")
                .notBlank(title, "title")
                .whenNotNull(title, c -> c.maxLength(title, MAX_TITLE_LENGTH, "title"))
                .notBlank(body, "body")
                .whenNotNull(body, c -> c.maxLength(body, MAX_BODY_LENGTH, "body"))
                .notNull(sightings, "sightings")
                .identifierSet(idSet(sightings), "sightings")
                .notNull(stakeouts, "stakeouts")
                .identifierSet(idSet(stakeouts), "stakeouts")
                .notNull(writtenOn, "writtenOn");
    }

    /** The ids as a set for the identifier check; a missing list stays missing so the null check names it. */
    private static <I> Set<I> idSet(List<I> ids) {
        return ids == null ? null : new LinkedHashSet<>(ids);
    }

    public Story withTitle(String title) {
        return new Story(id, writtenBy, title, body, sightings, stakeouts, writtenOn);
    }

    public Story withBody(String body) {
        return new Story(id, writtenBy, title, body, sightings, stakeouts, writtenOn);
    }

    public Story withSightings(List<SightingId> sightings) {
        return new Story(id, writtenBy, title, body, sightings, stakeouts, writtenOn);
    }

    public Story withStakeouts(List<StakeoutId> stakeouts) {
        return new Story(id, writtenBy, title, body, sightings, stakeouts, writtenOn);
    }

    public Story withoutSighting(SightingId sighting) {
        if (observer.state("withoutSighting", i -> i.notNull(sightings, "sightings")).observe(Level.WARN)
                .isNotValid()) {
            return this;
        }
        return withSightings(sightings.stream().filter(each -> !each.equals(sighting)).toList());
    }

    public Story withoutStakeout(StakeoutId stakeout) {
        if (observer.state("withoutStakeout", i -> i.notNull(stakeouts, "stakeouts")).observe(Level.WARN).isNotValid()) {
            return this;
        }
        return withStakeouts(stakeouts.stream().filter(each -> !each.equals(stakeout)).toList());
    }
}
