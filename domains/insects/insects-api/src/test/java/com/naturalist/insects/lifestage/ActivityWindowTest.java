package com.naturalist.insects.lifestage;

import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.time.MonthDay;

import static org.assertj.core.api.Assertions.assertThat;

/** A peak lies in its window, also when the window runs over the new year. */
class ActivityWindowTest {

    private static final Observer observer = Observer.forClass(ActivityWindowTest.class);

    @Test
    void noPeak_isValid() {
        MethodObserver methodObserver = observer.forMethod("noPeak_isValid");

        InvariantObservation result = methodObserver.observable(window("--04-01", null, "--06-30"), "subject");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint())).isEmpty();
    }

    @Test
    void peakOnAnEdge_isValid() {
        MethodObserver methodObserver = observer.forMethod("peakOnAnEdge_isValid");

        InvariantObservation result = methodObserver.observable(window("--04-01", "--06-30", "--06-30"), "subject");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint())).isEmpty();
    }

    @Test
    void peakAfterTheTail_isRefused() {
        MethodObserver methodObserver = observer.forMethod("peakAfterTheTail_isRefused");

        InvariantObservation result = methodObserver.observable(window("--04-01", "--07-01", "--06-30"), "subject");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactlyInAnyOrder(".subject.peakInWindow");
    }

    @Test
    void peakBeforeTheOnset_isRefused() {
        MethodObserver methodObserver = observer.forMethod("peakBeforeTheOnset_isRefused");

        InvariantObservation result = methodObserver.observable(window("--04-01", "--03-31", "--06-30"), "subject");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactlyInAnyOrder(".subject.peakInWindow");
    }

    @Test
    void peakOnEitherSideOfTheNewYear_isValid() {
        MethodObserver methodObserver = observer.forMethod("peakOnEitherSideOfTheNewYear_isValid");

        InvariantObservation result = methodObserver.observable(window("--11-01", "--01-15", "--02-28"), "subject");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint())).isEmpty();
    }

    @Test
    void peakOutsideAWindowOverTheNewYear_isRefused() {
        MethodObserver methodObserver = observer.forMethod("peakOutsideAWindowOverTheNewYear_isRefused");

        InvariantObservation result = methodObserver.observable(window("--11-01", "--07-01", "--02-28"), "subject");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactlyInAnyOrder(".subject.peakInWindow");
    }

    @Test
    void missingOnset_isReportedOnce() {
        MethodObserver methodObserver = observer.forMethod("missingOnset_isReportedOnce");

        InvariantObservation result = methodObserver.observable(window(null, "--07-01", "--06-30"), "subject");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactlyInAnyOrder(".subject.onset");
    }

    private static StagePhenology.ActivityWindow window(String onset, String peak, String tail) {
        return new StagePhenology.ActivityWindow(monthDay(onset), monthDay(peak), monthDay(tail), null);
    }

    private static MonthDay monthDay(String text) {
        return text == null ? null : MonthDay.parse(text);
    }
}
