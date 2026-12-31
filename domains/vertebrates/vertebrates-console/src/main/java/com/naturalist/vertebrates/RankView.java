package com.naturalist.vertebrates;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.ddd.NamedValues;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * One catalogued rank as the pages show it, whichever of the four it is, so that one template serves them all: its
 * scientific name, its common names, its description and its EOL page.
 */
public record RankView(VertebrateRankName name, String scientific, List<String> commonNames, Description description,
                       @Nullable EolPageId eolPage) {

    /** A name of several words says more than a nickname ("western fence lizard", "blue-belly"), so it comes first. */
    private static final Comparator<String> PLAIN_NAMES_FIRST = Comparator
            .comparing((String label) -> !label.contains(" "))
            .thenComparing(String.CASE_INSENSITIVE_ORDER);

    private static final Observer observer = Observer.forClass(RankView.class);

    public static RankView of(VertebrateOrder order) {
        observer.arguments("of", i -> i
                .namedEntity(order, "order"))
                .throwWhenInvalid();
        return new RankView(order.name(), NamedValues.value(order.order()), labels(order.commonNames()), order.description(),
                order.eolPage());
    }

    public static RankView of(VertebrateFamily family) {
        observer.arguments("of", i -> i
                .namedEntity(family, "family"))
                .throwWhenInvalid();
        return new RankView(family.name(), NamedValues.value(family.family()), labels(family.commonNames()), family.description(),
                family.eolPage());
    }

    public static RankView of(VertebrateGenus genus) {
        observer.arguments("of", i -> i
                .namedEntity(genus, "genus"))
                .throwWhenInvalid();
        return new RankView(genus.name(), NamedValues.value(genus.genus()), labels(genus.commonNames()), genus.description(),
                genus.eolPage());
    }

    /** A species by its two-word name, or by its epithet alone when its {@code genus} is not known. */
    public static RankView of(VertebrateSpecies species, @Nullable VertebrateGenus genus) {
        observer.arguments("of", i -> i
                .namedEntity(species, "species")
                .namedEntityOrNull(genus, "genus"))
                .throwWhenInvalid();
        String epithet = NamedValues.value(species.epithet());
        return new RankView(species.name(), genus == null ? epithet : NamedValues.value(genus.genus()) + " " + epithet,
                labels(species.commonNames()), species.description(), species.eolPage());
    }

    private static List<String> labels(Set<CommonName> commonNames) {
        return commonNames.stream()
                .map(CommonName::value)
                .sorted(PLAIN_NAMES_FIRST)
                .map(label -> label.substring(0, 1).toUpperCase(Locale.ROOT) + label.substring(1))
                .toList();
    }

    /** The first common name, or the scientific one for a rank with none. */
    public String title() {
        return commonNames.isEmpty() ? scientific : commonNames.getFirst();
    }

    public List<String> otherNames() {
        return commonNames.stream()
                .skip(1)
                .toList();
    }

    /** "Order", "Family", "Genus" or "Species". */
    public String rankLabel() {
        return name.rank().label();
    }

    /** "the family Viperidae", as a sentence names it. */
    public String inWords() {
        return "the " + rankLabel().toLowerCase(Locale.ROOT) + " " + scientific;
    }

    public String url() {
        return VertebratePages.of(name);
    }
}
