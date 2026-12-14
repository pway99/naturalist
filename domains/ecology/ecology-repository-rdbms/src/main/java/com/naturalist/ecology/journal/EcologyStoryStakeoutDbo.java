package com.naturalist.ecology.journal;

import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.StakeoutId;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.persistence.Fk;

import java.util.function.Consumer;

/** Child row for one stakeout a story links, in the order the story lists them. Both keys cascade. */
@DboSchema(table = "story_stakeout", primaryKey = "story_id,ordinal",
        foreignKeys = {
                @Fk(columns = "story_id", references = "story(id)"),
                @Fk(columns = "stakeout_id", references = "stakeout(id)")},
        entity = Story.class)
final class EcologyStoryStakeoutDbo implements Dbo {
    String storyId;      // parent UUID as text; the mapper casts it (::uuid)
    Integer ordinal;
    String stakeoutId;      // the linked stakeout's UUID as text

    private static final Observer observer = Observer.forClass(EcologyStoryStakeoutDbo.class);

    static EcologyStoryStakeoutDbo from(String storyId, Integer ordinal, StakeoutId stakeout) {
        observer.arguments("from", i -> i
                .notBlank(storyId, "storyId")
                .notNull(ordinal, "ordinal")
                .entityId(stakeout, "stakeout"))
                .throwWhenInvalid();
        EcologyStoryStakeoutDbo d = new EcologyStoryStakeoutDbo();
        d.storyId = storyId;
        d.ordinal = ordinal;
        d.stakeoutId = NamedValues.value(stakeout).toString();
        return d;
    }

    StakeoutId toStakeoutId() {
        observer.state("toStakeoutId", s -> s.observable(this, "row")).observe(Level.WARN);
        return NamedValues.read(StakeoutId.class, stakeoutId);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .notBlank(storyId, "storyId")
                .notNull(ordinal, "ordinal")
                .isTrue(NamedValues.read(StakeoutId.class, stakeoutId) != null, "stakeoutId");
    }
}
