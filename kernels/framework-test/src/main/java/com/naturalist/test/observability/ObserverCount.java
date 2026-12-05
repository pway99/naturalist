package com.naturalist.test.observability;

import com.naturalist.observability.MeterNames;
import com.naturalist.observability.Observer;
import java.util.Map;

/**
 * One count a test caught: the meter it went to and its tags. An {@link Observer} observation is a count on
 * {@link MeterNames#CHECK}; its accessors read the tags {@link MeterNames} names, and are null where the
 * observation carries no such tag (a constraint has no {@code handling}, a caught failure no {@code constraint}).
 */
public record ObserverCount(String meter, Map<String, String> tags) {

    public ObserverCount {
        tags = Map.copyOf(tags);
    }

    /** {@code Class.method.label}: the observation point. */
    public String name() {
        return tags.get(MeterNames.NAME);
    }

    public String className() {
        return tags.get(MeterNames.CLASS);
    }

    public String method() {
        return tags.get(MeterNames.METHOD);
    }

    /** {@code argument}, {@code state}, {@code invariant} or {@code caught}. */
    public String kind() {
        return tags.get(MeterNames.KIND);
    }

    public String level() {
        return tags.get(MeterNames.LEVEL);
    }

    /** {@code held} or {@code violated}. */
    public String outcome() {
        return tags.get(MeterNames.OUTCOME);
    }

    public String constraint() {
        return tags.get(MeterNames.CONSTRAINT);
    }

    public String exception() {
        return tags.get(MeterNames.EXCEPTION);
    }

    public String handling() {
        return tags.get(MeterNames.HANDLING);
    }

    public String tag(String key) {
        return tags.get(key);
    }

    public boolean violated() {
        return MeterNames.VIOLATED.equals(outcome());
    }
}
