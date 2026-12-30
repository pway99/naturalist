package com.naturalist.vertebrates;

import com.naturalist.ddd.Enums;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.persistence.Fk;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/** One of the times of a {@link VertebrateActivity}, a row of {@code vertebrate_activity_time}. */
@DboSchema(table = "vertebrate_activity_time", primaryKey = "activity_id,time_of_day",
        foreignKeys = @Fk(columns = "activity_id", references = "vertebrate_activity(id)"),
        entity = VertebrateActivity.class)
final class VertebrateActivityTimeDbo implements Dbo {
    String activityId;   // the VertebrateActivityId's UUID as text
    String timeOfDay;

    private static final Observer observer = Observer.forClass(VertebrateActivityTimeDbo.class);

    static VertebrateActivityTimeDbo from(VertebrateActivityId id, ActivityTime value) {
        observer.arguments("from", i -> i
                .entityId(id, "id")
                .notNull(value, "value"))
                .throwWhenInvalid();
        VertebrateActivityTimeDbo row = new VertebrateActivityTimeDbo();
        row.activityId = NamedValues.value(id).toString();
        row.timeOfDay = value.name();
        return row;
    }

    /** Null when the stored word is none of ours: the fact that holds it is then invalid, and its reader decides. */
    @Nullable
    ActivityTime toActivityTime() {
        observer.state("toActivityTime", s -> s.observable(this, "row")).observe(Level.WARN);
        return Enums.named(ActivityTime.class, timeOfDay);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .isTrue(NamedValues.read(VertebrateActivityId.class, activityId) != null, "activityId")
                .notBlank(timeOfDay, "timeOfDay")
                .enumValue(timeOfDay, ActivityTime.class, "timeOfDay");
    }
}
