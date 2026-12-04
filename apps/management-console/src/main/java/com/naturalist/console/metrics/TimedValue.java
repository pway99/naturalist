package com.naturalist.console.metrics;

import java.time.Instant;

/**
 * One point of a range series.
 *
 * @param at    the evaluation time
 * @param value the value there, always finite
 */
public record TimedValue(Instant at, double value) {
}
