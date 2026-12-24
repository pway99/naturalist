package com.naturalist.observability;

import com.naturalist.ddd.Criteria;
import com.naturalist.ddd.DomainEvent;
import com.naturalist.ddd.ReadModel;
import com.naturalist.ddd.Request;
import com.naturalist.ddd.ValueObject;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.Consumer;

import static com.naturalist.observability.Rules.except;
import static com.naturalist.observability.Rules.only;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * A consumer observes an observable by the rules its process needs: {@link Rules#only} runs the rules it picks,
 * {@link Rules#except} all but those, and a pick that names no rule is never silently valid.
 */
class RulesTest {

    private static final String SCOPE = "RulesTest.observe.";
    private static final MethodObserver methodObserver = Observer.forClass(RulesTest.class).forMethod("observe");

    /** The place breaks its own rule, the title is missing, and the rule across the two is broken with them. */
    private static final Walk BROKEN = new Walk(" ", new Place(" "), null);

    @Test
    void only_runsThePickedRule_underTheNameAFullCheckGivesIt() {
        InvariantObservation picked = methodObserver.arguments(i -> i.valueObject(BROKEN, "walk", only(Walk::place)));

        assertThat(picked.violationNames()).containsExactly(SCOPE + "walk.place.town");
        assertThat(methodObserver.arguments(i -> i.valueObject(BROKEN, "walk")).violationNames())
                .contains(SCOPE + "walk.place.town");
    }

    @Test
    void only_aBrokenRuleNotPicked_isValid() {
        Walk untitled = new Walk(" ", new Place("Davis"), null);

        InvariantObservation picked = methodObserver.arguments(i -> i.valueObject(untitled, "walk", only(Walk::place)));

        assertThat(picked.isNotValid()).isFalse();
        assertThat(picked.constraints()).extracting(Constraint::name)
                .containsExactlyInAnyOrder(SCOPE + "walk", SCOPE + "walk.place", SCOPE + "walk.place.town");
    }

    @Test
    void only_severalPicks_runsEachRuleOfEachName() {
        Walk longTitle = new Walk("a title that is too long", new Place(" "), null);

        assertThat(methodObserver.arguments(i -> i.valueObject(longTitle, "walk", only(Walk::title, Walk::place)))
                .violationNames())
                .containsExactlyInAnyOrder(SCOPE + "walk.title", SCOPE + "walk.place.town");
    }

    @Test
    void except_runsEveryOtherRule() {
        assertThat(methodObserver.state(s -> s.valueObject(BROKEN, "walk", except(Walk::place))).violationNames())
                .containsExactlyInAnyOrder(SCOPE + "walk.title", SCOPE + "walk.titleNamesPlace");
    }

    @Test
    void aRuleAcrossParts_isPickedByTheMethodThatComputesIt() {
        assertThat(methodObserver.state(s -> s.valueObject(BROKEN, "walk", only(Walk::titleNamesPlace)))
                .violationNames())
                .containsExactly(SCOPE + "walk.titleNamesPlace");
    }

    @Test
    void aNullObservable_failsUnderItsOwnName_andPassesAnOrNullCheck() {
        Walk missing = null;

        assertThat(methodObserver.arguments(i -> i.valueObject(missing, "walk", only(Walk::place))).violationNames())
                .containsExactly(SCOPE + "walk");
        assertThat(methodObserver.arguments(i -> i.valueObjectOrNull(missing, "walk", only(Walk::place)))
                .isNotValid()).isFalse();
        assertThat(methodObserver.arguments(i -> i.valueObjectOrNull(BROKEN, "walk", only(Walk::place)))
                .violationNames()).containsExactly(SCOPE + "walk.place.town");
    }

    @Test
    void aPickThatNamesNoRule_fails() {
        Place place = new Place("Davis");

        assertThat(methodObserver.arguments(i -> i.valueObject(place, "place", only(Place::shout))).violationNames())
                .containsExactly(SCOPE + "place.shout");
        assertThat(methodObserver.arguments(i -> i.valueObject(place, "place", except(Place::shout))).violationNames())
                .containsExactly(SCOPE + "place.shout");
    }

    @Test
    void aPickOfAConditionalRule_passesWhileTheConditionDoesNotHold() {
        Walk noNote = new Walk("Davis", new Place("Davis"), null);
        Walk blankNote = new Walk("Davis", new Place("Davis"), " ");

        assertThat(methodObserver.arguments(i -> i.valueObject(noNote, "walk", only(Walk::note))).isNotValid()).isFalse();
        assertThat(methodObserver.arguments(i -> i.valueObject(blankNote, "walk", only(Walk::note))).violationNames())
                .containsExactly(SCOPE + "walk.note");
    }

    @Test
    void aLambda_hasNoNameToPickBy_andFails() {
        Walk valid = new Walk("Davis", new Place("Davis"), null);

        assertThat(methodObserver.arguments(i -> i.valueObject(valid, "walk", only(walk -> walk.place())))
                .violationNames()).containsExactly(SCOPE + "walk.unnamedRule");
    }

    @Test
    void aPickHandedOnAsAnArgument_keepsItsName() {
        assertThat(checked(Walk::place).violationNames()).containsExactly(SCOPE + "walk.place.town");
    }

    private static InvariantObservation checked(Rule<Walk> part) {
        return methodObserver.arguments(i -> i.valueObject(BROKEN, "walk", only(part)));
    }

    @Test
    void aFilter_judgesEachElementByThePickedRules() {
        Walk untitled = new Walk(" ", new Place("Davis"), null);

        assertThat(List.of(BROKEN, untitled).stream()
                .filter(methodObserver.validState(Level.WARN, (s, walk) -> s
                        .valueObject(walk, "walk", only(Walk::place)))))
                .containsExactly(untitled);
    }

    @Test
    void everyKindTakesAPick() {
        Page page = new Page(BROKEN, " ");
        Search search = new Search(" ", 0);
        Task task = new Task(" ", 0);
        Done done = new Done(" ", 0);

        assertThat(methodObserver.state(s -> s
                .readModel(page, "readModel", only(Page::heading))
                .readModelOrNull(page, "readModelOrNull", only(Page::heading))
                .criteria(search, "criteria", only(Search::text))
                .criteriaOrNull(search, "criteriaOrNull", only(Search::text))
                .request(task, "request", only(Task::order))
                .requestOrNull(task, "requestOrNull", only(Task::order))
                .domainEvent(done, "domainEvent", only(Done::what))
                .domainEventOrNull(done, "domainEventOrNull", only(Done::what))
                .observable(page, "observable", only(Page::heading))
                .observableOrNull(page, "observableOrNull", only(Page::heading)))
                .violationNames())
                .containsExactlyInAnyOrder(SCOPE + "readModel.heading", SCOPE + "readModelOrNull.heading",
                        SCOPE + "criteria.text", SCOPE + "criteriaOrNull.text",
                        SCOPE + "request.order", SCOPE + "requestOrNull.order",
                        SCOPE + "domainEvent.what", SCOPE + "domainEventOrNull.what",
                        SCOPE + "observable.heading", SCOPE + "observableOrNull.heading");
    }

    private record Search(String text, Integer limit) implements Criteria {

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .notBlank(text, "text")
                    .atLeast(limit, 1, "limit");
        }
    }

    private record Task(String order, Integer attempts) implements Request {

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .notBlank(order, "order")
                    .atLeast(attempts, 1, "attempts");
        }
    }

    private record Done(String what, Integer count) implements DomainEvent {

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .notBlank(what, "what")
                    .atLeast(count, 1, "count");
        }
    }

    private record Page(Walk walk, String heading) implements ReadModel {

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .valueObject(walk, "walk")
                    .notBlank(heading, "heading");
        }
    }

    private record Walk(String title, Place place, @Nullable String note) implements ValueObject {

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .notBlank(title, "title")
                    .maxLength(title, 12, "title")
                    .valueObject(place, "place")
                    .whenNotNull(note, c -> c.notBlank(note, "note"))
                    .isTrue(titleNamesPlace(), "titleNamesPlace");
        }

        boolean titleNamesPlace() {
            return title != null && place != null && !title.isBlank() && title.contains(place.town());
        }
    }

    private record Place(String town) implements ValueObject {

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i.notBlank(town, "town");
        }

        String shout() {
            return town + "!";
        }
    }
}
