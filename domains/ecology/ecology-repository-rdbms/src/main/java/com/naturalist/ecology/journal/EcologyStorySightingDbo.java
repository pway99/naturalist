package com.naturalist.ecology.journal;

import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.SightingId;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.persistence.Fk;

import java.util.function.Consumer;

/** Child row for one sighting a story links, in the order the story lists them. Both keys cascade. */
@DboSchema(table = "story_sighting", primaryKey = "story_id,ordinal",
        foreignKeys = {
                @Fk(columns = "story_id", references = "story(id)"),
                @Fk(columns = "sighting_id", references = "sighting(id)")},
        entity = Story.class)
final class EcologyStorySightingDbo implements Dbo {
    String storyId;      // parent UUID as text; the mapper casts it (::uuid)
    Integer ordinal;
    String sightingId;   // the linked sighting's UUID as text

    private static final Observer observer = Observer.forClass(EcologyStorySightingDbo.class);

    static EcologyStorySightingDbo from(String storyId, Integer ordinal, SightingId sighting) {
        observer.arguments("from", i -> i
                .notBlank(storyId, "storyId")
                .notNull(ordinal, "ordinal")
                .entityId(sighting, "sighting"))
                .throwWhenInvalid();
        EcologyStorySightingDbo d = new EcologyStorySightingDbo();
        d.storyId = storyId;
        d.ordinal = ordinal;
        d.sightingId = NamedValues.value(sighting).toString();
        return d;
    }

    SightingId toSightingId() {
        observer.state("toSightingId", s -> s.observable(this, "row")).observe(Level.WARN);
        return NamedValues.read(SightingId.class, sightingId);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .notBlank(storyId, "storyId")
                .notNull(ordinal, "ordinal")
                .isTrue(NamedValues.read(SightingId.class, sightingId) != null, "sightingId");
    }
}
