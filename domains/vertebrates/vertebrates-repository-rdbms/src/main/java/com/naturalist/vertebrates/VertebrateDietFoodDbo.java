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

/** One of the foods of a {@link VertebrateDiet}, a row of {@code vertebrate_diet_food}. */
@DboSchema(table = "vertebrate_diet_food", primaryKey = "diet_id,food",
        foreignKeys = @Fk(columns = "diet_id", references = "vertebrate_diet(id)"),
        entity = VertebrateDiet.class)
final class VertebrateDietFoodDbo implements Dbo {
    String dietId;   // the VertebrateDietId's UUID as text
    String food;

    private static final Observer observer = Observer.forClass(VertebrateDietFoodDbo.class);

    static VertebrateDietFoodDbo from(VertebrateDietId id, VertebrateFood value) {
        observer.arguments("from", i -> i
                .entityId(id, "id")
                .notNull(value, "value"))
                .throwWhenInvalid();
        VertebrateDietFoodDbo row = new VertebrateDietFoodDbo();
        row.dietId = NamedValues.value(id).toString();
        row.food = value.name();
        return row;
    }

    /** Null when the stored word is none of ours: the fact that holds it is then invalid, and its reader decides. */
    @Nullable
    VertebrateFood toFood() {
        observer.state("toFood", s -> s.observable(this, "row")).observe(Level.WARN);
        return Enums.named(VertebrateFood.class, food);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .isTrue(NamedValues.read(VertebrateDietId.class, dietId) != null, "dietId")
                .notBlank(food, "food")
                .enumValue(food, VertebrateFood.class, "food");
    }
}
