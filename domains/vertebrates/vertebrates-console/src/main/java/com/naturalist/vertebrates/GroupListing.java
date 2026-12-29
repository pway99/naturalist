package com.naturalist.vertebrates;

import com.naturalist.clades.CladeName;
import com.naturalist.observability.Observer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * One group's list, the birds or the reptiles, in sections a person would look under. Each order is a section, except
 * Squamata: its families are listed as snakes, as lizards, or, while nobody has said which, as not sorted yet. Every rank
 * is reachable: a genus with no species, and a family with no genus, has a card of its own.
 */
public record GroupListing(List<Section> sections) {

    /** A heading with the rank it links to, and its animals by name. */
    public record Section(String title, String url, List<RankView> cards) {
    }

    private static final VertebrateOrderName SQUAMATA = VertebrateOrderName.of("squamata");
    private static final CladeName SNAKES = CladeName.of("serpentes");

    private static final Comparator<RankView> BY_TITLE =
            Comparator.comparing(RankView::title, String.CASE_INSENSITIVE_ORDER);

    private static final Observer observer = Observer.forClass(GroupListing.class);

    /** The listing of {@code orders}, with the families, genera and species below them. The caller has checked each. */
    public static GroupListing of(List<VertebrateOrder> orders, List<VertebrateFamily> families,
                                  List<VertebrateGenus> genera, List<VertebrateSpecies> species) {
        observer.arguments("of", i -> i
                .observableCollection(orders, "orders")
                .observableCollection(families, "families")
                .observableCollection(genera, "genera")
                .observableCollection(species, "species"))
                .throwWhenInvalid();
        Map<VertebrateOrderName, List<VertebrateFamily>> familiesOf = families.stream()
                .collect(Collectors.groupingBy(VertebrateFamily::orderName));
        Map<VertebrateFamilyName, List<VertebrateGenus>> generaOf = genera.stream()
                .collect(Collectors.groupingBy(VertebrateGenus::familyName));
        Map<VertebrateGenusName, List<VertebrateSpecies>> speciesOf = species.stream()
                .collect(Collectors.groupingBy(VertebrateSpecies::genusName));
        Function<List<VertebrateFamily>, List<RankView>> cards = under -> under.stream()
                .flatMap(family -> cardsOf(family, generaOf, speciesOf))
                .sorted(BY_TITLE)
                .toList();

        List<Section> sections = new ArrayList<>();
        for (VertebrateOrder order : orders) {
            RankView view = RankView.of(order);
            List<VertebrateFamily> under = familiesOf.getOrDefault(order.name(), List.of());
            if (order.name().equals(SQUAMATA) && !under.isEmpty()) {
                addIfAny(sections, "Lizards", view.url(), cards.apply(under.stream()
                        .filter(family -> family.placedIn() != null && !family.placedIn().equals(SNAKES))
                        .toList()));
                addIfAny(sections, "Snakes", view.url(), cards.apply(under.stream()
                        .filter(family -> SNAKES.equals(family.placedIn()))
                        .toList()));
                addIfAny(sections, "Snakes and lizards, not sorted yet", view.url(), cards.apply(under.stream()
                        .filter(family -> family.placedIn() == null)
                        .toList()));
            } else {
                sections.add(new Section(view.title(), view.url(), cards.apply(under)));
            }
        }
        sections.sort(Comparator.comparing(Section::title, String.CASE_INSENSITIVE_ORDER));
        return new GroupListing(List.copyOf(sections));
    }

    private static void addIfAny(List<Section> sections, String title, String url, List<RankView> cards) {
        if (!cards.isEmpty()) {
            sections.add(new Section(title, url, cards));
        }
    }

    private static Stream<RankView> cardsOf(VertebrateFamily family,
                                            Map<VertebrateFamilyName, List<VertebrateGenus>> generaOf,
                                            Map<VertebrateGenusName, List<VertebrateSpecies>> speciesOf) {
        List<VertebrateGenus> genera = generaOf.getOrDefault(family.name(), List.of());
        if (genera.isEmpty()) {
            return Stream.of(RankView.of(family));
        }
        return genera.stream().flatMap(genus -> {
            List<VertebrateSpecies> species = speciesOf.getOrDefault(genus.name(), List.of());
            return species.isEmpty()
                    ? Stream.of(RankView.of(genus))
                    : species.stream().map(one -> RankView.of(one, genus));
        });
    }
}
