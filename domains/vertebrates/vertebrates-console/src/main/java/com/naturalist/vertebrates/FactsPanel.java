package com.naturalist.vertebrates;

import com.naturalist.observability.Observer;
import com.naturalist.vertebrates.bird.BirdNesting;
import com.naturalist.vertebrates.bird.ChickDevelopment;
import com.naturalist.vertebrates.bird.NestType;
import com.naturalist.vertebrates.reptile.BirthMode;
import com.naturalist.vertebrates.reptile.ReptileBirth;
import com.naturalist.vertebrates.reptile.ReptileVenom;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * What a rank page says beyond the description: the safety notice, first on a reptile's page, and one row for each fact
 * someone recorded. A fact taken from a rank above says which one it is true of.
 */
public record FactsPanel(@Nullable Safety safety, List<Row> rows) {

    /** A fact as a label and its words; {@code trueOf} names the rank above it was recorded for, or is null. */
    public record Row(String label, String value, @Nullable String trueOf) {
    }

    /**
     * The words on a reptile's page about touching it. {@code dangerous} draws the notice as a danger, in words and
     * outline as well as colour.
     */
    public record Safety(Boolean dangerous, String headline, String advice, @Nullable String trueOf) {
    }

    private static final String WATCH = "Watch it and leave it be: don't touch it.";

    private static final Safety UNKNOWN =
            new Safety(false, "We don't know yet if this is venomous. Don't touch it.",
                    "Watch it and leave it be.", null);

    private static final Observer observer = Observer.forClass(FactsPanel.class);

    /**
     * The panel for {@code facts}, naming each inherited fact's rank from {@code ancestors}. A page whose facts could not
     * be read shows the notice for an animal we know nothing of, since it may be a reptile's.
     */
    public static FactsPanel of(@Nullable VertebrateFacts facts, List<RankView> ancestors) {
        observer.arguments("of", i -> i
                .readModelOrNull(facts, "facts")
                .notNull(ancestors, "ancestors"))
                .throwWhenInvalid();
        if (facts == null) {
            return new FactsPanel(UNKNOWN, List.of());
        }
        List<Row> rows = new ArrayList<>();
        VertebrateDiet diet = facts.diet();
        if (diet != null) {
            rows.add(new Row("Eats", words(diet.foods(), FactsPanel::wordsFor), trueOf(facts, diet, ancestors)));
        }
        VertebrateActivity activity = facts.activity();
        if (activity != null) {
            rows.add(new Row("Active", words(activity.times(), FactsPanel::wordsFor), trueOf(facts, activity, ancestors)));
        }
        BirdNesting nesting = facts.nesting();
        if (nesting != null && nesting.nest() != null) {
            rows.add(new Row("Nest", wordsFor(nesting.nest()), trueOf(facts, nesting, ancestors)));
        }
        if (nesting != null && nesting.chicks() != null) {
            rows.add(new Row("Chicks", wordsFor(nesting.chicks()), trueOf(facts, nesting, ancestors)));
        }
        ReptileBirth birth = facts.birth();
        if (birth != null) {
            rows.add(new Row("Young", wordsFor(birth.mode()), trueOf(facts, birth, ancestors)));
        }
        return new FactsPanel(safetyOf(facts, ancestors), List.copyOf(rows));
    }

    private static @Nullable Safety safetyOf(VertebrateFacts facts, List<RankView> ancestors) {
        ReptileVenom venom = facts.venom();
        if (venom == null) {
            return facts.group() == VertebrateGroup.REPTILE ? UNKNOWN : null;
        }
        String trueOf = trueOf(facts, venom, ancestors);
        String advice = venom.advice() == null ? WATCH : venom.advice();
        return switch (venom.status()) {
            case DANGEROUS -> new Safety(true, "VENOMOUS. A bite is dangerous to people.", advice, trueOf);
            case MILD -> new Safety(false,
                    "Mild venom. Nobody has reported it as dangerous to people.", advice, trueOf);
            case NOT_VENOMOUS -> new Safety(false, "Not venomous.", advice, trueOf);
        };
    }

    private static @Nullable String trueOf(VertebrateFacts facts, VertebrateFact<?> fact, List<RankView> ancestors) {
        if (!facts.inherited(fact)) {
            return null;
        }
        return ancestors.stream()
                .filter(ancestor -> ancestor.name().equals(fact.subject()))
                .map(RankView::inWords)
                .findFirst()
                .orElseGet(() -> "the " + fact.subject().rank().label().toLowerCase(Locale.ROOT) + " it belongs to");
    }

    private static <E extends Enum<E>> String words(Set<E> values, Function<E, String> word) {
        return values.stream()
                .sorted()
                .map(word)
                .collect(Collectors.joining(", "));
    }

    private static String wordsFor(VertebrateFood food) {
        return switch (food) {
            case AMPHIBIANS -> "frogs and other amphibians";
            case BIRDS -> "birds";
            case CARRION -> "dead animals";
            case EGGS -> "eggs";
            case FISH -> "fish";
            case FRUIT -> "fruit";
            case INVERTEBRATES -> "insects, worms and other small creatures";
            case MAMMALS -> "mammals";
            case NECTAR -> "nectar";
            case NUTS -> "nuts";
            case PLANTS -> "plants";
            case REPTILES -> "reptiles";
            case SEEDS -> "seeds";
        };
    }

    private static String wordsFor(ActivityTime time) {
        return switch (time) {
            case DAY -> "by day";
            case NIGHT -> "at night";
            case TWILIGHT -> "at dawn and dusk";
        };
    }

    private static String wordsFor(NestType nest) {
        return switch (nest) {
            case BORROWED -> "one another animal built";
            case CAVITY -> "a hole, such as one in a tree";
            case CUP -> "a cup";
            case GROUND -> "a hollow in the ground";
            case NONE -> "none: the eggs lie on bare ground, rock or wood";
            case PLATFORM -> "a platform of sticks or plants";
        };
    }

    private static String wordsFor(ChickDevelopment chicks) {
        return switch (chicks) {
            case HELPLESS -> "helpless when they hatch";
            case UP_AND_RUNNING -> "up and running soon after they hatch";
        };
    }

    private static String wordsFor(BirthMode mode) {
        return switch (mode) {
            case EGGS -> "hatch from eggs";
            case LIVE_YOUNG -> "born live";
        };
    }
}
