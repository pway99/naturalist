package com.naturalist.observability;

import com.naturalist.ddd.ValueObject;
import com.naturalist.ddd.WebAddress;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import static com.naturalist.observability.Rules.except;
import static com.naturalist.observability.Rules.only;
import static org.assertj.core.api.Assertions.assertThat;

/** {@link Constraints#entries}: one check runs on every key of a map and one on every value. */
class EntriesConstraintTest {

    private static final String SCOPE = "EntriesConstraintTest.observe.";
    private static final MethodObserver methodObserver = Observer.forClass(EntriesConstraintTest.class).forMethod("observe");

    private static final WebAddress PAGE = WebAddress.of("https://eol.org/pages/344");
    private static final WebAddress OTHER_PAGE = WebAddress.of("https://eol.org/pages/345");
    private static final WebAddress NO_PAGE = WebAddress.of("not an address");
    private static final WebAddress NO_PAGE_EITHER = WebAddress.of("nor this");
    private static final Place PLACE = new Place("Davis");
    private static final Place NAMELESS = new Place(" ");

    @Test
    void validEntries_andNoEntries_areValid() {
        assertThat(violations(Map.of(PAGE, PLACE))).isEmpty();
        assertThat(violations(Map.of())).isEmpty();
    }

    @Test
    void aMissingMap_isCountedUnderTheMapsOwnName() {
        assertThat(violations(null)).containsExactly(SCOPE + "places");
    }

    @Test
    void aMissingKey_isCountedUnderTheKeysName() {
        assertThat(violations(Collections.singletonMap(null, PLACE))).containsExactly(SCOPE + "places.page");
    }

    @Test
    void aMissingValue_isCountedUnderTheValuesName() {
        assertThat(violations(Collections.singletonMap(PAGE, null))).containsExactly(SCOPE + "places.place");
    }

    @Test
    void anInvalidKey_andAnInvalidValue_areBothCounted_theValueByItsOwnRule() {
        assertThat(violations(Map.of(NO_PAGE, NAMELESS)))
                .containsExactlyInAnyOrder(SCOPE + "places.page", SCOPE + "places.place.town");
    }

    @Test
    void aRuleManyEntriesBreak_isCountedOnce() {
        InvariantObservation observed = observe(Map.of(NO_PAGE, NAMELESS, NO_PAGE_EITHER, new Place(""), PAGE, PLACE));

        assertThat(observed.violations()).extracting(Constraint::name)
                .containsExactlyInAnyOrder(SCOPE + "places.page", SCOPE + "places.place.town");
    }

    @Test
    void aValueThatIsACollection_isCheckedByItsOwnConstraint() {
        Map<WebAddress, List<Place>> places = Map.of(PAGE, List.of(NAMELESS), OTHER_PAGE, Arrays.asList(PLACE, null));

        InvariantObservation observed = methodObserver.arguments(i -> i
                .entries(places, "places",
                        (c, page) -> c.webAddress(page, "page"),
                        (c, found) -> c.observableCollection(found, "found")));

        assertThat(observed.violationNames())
                .containsExactlyInAnyOrder(SCOPE + "places.found", SCOPE + "places.found.town");
    }

    @Test
    void aPickByThePartsName_coversKeysAndValues() {
        Atlas broken = new Atlas(" ", Map.of(NO_PAGE, NAMELESS));

        assertThat(methodObserver.arguments(i -> i.valueObject(broken, "atlas", only(Atlas::places))).violationNames())
                .containsExactlyInAnyOrder(SCOPE + "atlas.places.page", SCOPE + "atlas.places.place.town");
        assertThat(methodObserver.arguments(i -> i.valueObject(broken, "atlas", except(Atlas::places))).violationNames())
                .containsExactly(SCOPE + "atlas.title");
    }

    private static Set<String> violations(Map<WebAddress, Place> places) {
        return observe(places).violationNames();
    }

    private static InvariantObservation observe(Map<WebAddress, Place> places) {
        return methodObserver.arguments(i -> i
                .entries(places, "places",
                        (c, page) -> c.webAddress(page, "page"),
                        (c, place) -> c.valueObject(place, "place")));
    }

    private record Place(String town) implements ValueObject {

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i.notBlank(town, "town");
        }
    }

    private record Atlas(String title, Map<WebAddress, Place> places) implements ValueObject {

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .notBlank(title, "title")
                    .entries(places, "places",
                            (c, page) -> c.webAddress(page, "page"),
                            (c, place) -> c.valueObject(place, "place"));
        }
    }
}
