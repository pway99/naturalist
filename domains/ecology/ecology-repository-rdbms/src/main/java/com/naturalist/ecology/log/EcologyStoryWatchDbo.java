package com.naturalist.ecology.log;

import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.WatchId;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.persistence.Fk;

import java.util.function.Consumer;

/** Child row for one watch a story links, in the order the story lists them. Both keys cascade. */
@DboSchema(table = "story_watch", primaryKey = "story_id,ordinal",
        foreignKeys = {
                @Fk(columns = "story_id", references = "story(id)"),
                @Fk(columns = "watch_id", references = "watch(id)")},
        entity = Story.class)
final class EcologyStoryWatchDbo implements Dbo {
    String storyId;      // parent UUID as text; the mapper casts it (::uuid)
    Integer ordinal;
    String watchId;      // the linked watch's UUID as text

    private static final Observer observer = Observer.forClass(EcologyStoryWatchDbo.class);

    static EcologyStoryWatchDbo from(String storyId, Integer ordinal, WatchId watch) {
        observer.arguments("from", i -> i
                .notBlank(storyId, "storyId")
                .notNull(ordinal, "ordinal")
                .entityId(watch, "watch"))
                .throwWhenInvalid();
        EcologyStoryWatchDbo d = new EcologyStoryWatchDbo();
        d.storyId = storyId;
        d.ordinal = ordinal;
        d.watchId = NamedValues.value(watch).toString();
        return d;
    }

    WatchId toWatchId() {
        observer.state("toWatchId", s -> s.observable(this, "row")).observe(Level.WARN);
        return NamedValues.read(WatchId.class, watchId);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .notBlank(storyId, "storyId")
                .notNull(ordinal, "ordinal")
                .isTrue(NamedValues.read(WatchId.class, watchId) != null, "watchId");
    }
}
