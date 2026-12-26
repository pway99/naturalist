package com.naturalist.ecology.journal;

import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.StoryId;
import com.naturalist.ecology.StakeoutId;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;

import java.time.Instant;
import java.util.List;
import java.util.function.Consumer;

/**
 * Persistence view of a {@link Story}: the parent row only. The sightings and stakeouts it links are two child
 * tables ({@link EcologyStorySightingDbo}, {@link EcologyStoryStakeoutDbo}) the adapter loads in one batched select
 * each.
 */
@DboSchema(table = "story", primaryKey = "id", entity = Story.class)
final class EcologyStoryDbo implements Dbo {
    String id;           // the StoryId's UUID as text; the mapper casts it (::uuid)
    String writtenBy;    // naturalist slug (cross-domain, no FK)
    String title;
    String body;
    Instant writtenOn;

    private static final Observer observer = Observer.forClass(EcologyStoryDbo.class);

    static EcologyStoryDbo from(Story story) {
        observer.arguments("from", i -> i
                .namedEntity(story, "story"))
                .throwWhenInvalid();
        EcologyStoryDbo d = new EcologyStoryDbo();
        d.id = NamedValues.value(story.id()).toString();
        d.writtenBy = NamedValues.value(story.writtenBy());
        d.title = story.title();
        d.body = story.body();
        d.writtenOn = story.writtenOn();
        return d;
    }

    Story toEntity(List<SightingId> sightings, List<StakeoutId> stakeouts) {
        MethodObserver methodObserver = observer.forMethod("toEntity");
        List<SightingId> sightingsOrNone = methodObserver.arguments(i -> i
                .notNull(sightings, "sightings"))
                .observe(Level.WARN)
                .whenValid(() -> sightings)
                .otherwise(List::of);
        List<StakeoutId> stakeoutsOrNone = methodObserver.arguments(i -> i
                .notNull(stakeouts, "stakeouts"))
                .observe(Level.WARN)
                .whenValid(() -> stakeouts)
                .otherwise(List::of);
        methodObserver.state(s -> s.observable(this, "row")).observe(Level.WARN);
        return new Story(
                NamedValues.read(StoryId.class, id),
                NaturalistName.of(writtenBy),
                title,
                body,
                sightingsOrNone,
                stakeoutsOrNone,
                writtenOn);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .isTrue(NamedValues.read(StoryId.class, id) != null, "id")
                .kebabFormat(writtenBy, "writtenBy")
                .maxLength(writtenBy, NaturalistName.MAX_LENGTH, "writtenBy")
                .notBlank(title, "title")
                .maxLength(title, Story.MAX_TITLE_LENGTH, "title")
                .notBlank(body, "body")
                .notNull(writtenOn, "writtenOn");
    }
}
