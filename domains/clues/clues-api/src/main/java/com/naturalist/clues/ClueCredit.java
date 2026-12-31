package com.naturalist.clues;

import com.naturalist.ddd.ReadModel;
import com.naturalist.ddd.WebAddress;
import com.naturalist.observability.Constraints;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/**
 * Whose record a clue's answer rests on, and who collected it for EOL.
 *
 * @param original      the observation or the dataset, as plain text
 * @param originalLink  where the original can be read; null when the record gives no valid address
 * @param collector     who collected the record and passed it to EOL, as plain text
 * @param collectorLink where the collector asks to be cited; null when we know no such address
 * @param record        EOL's page for the record
 */
public record ClueCredit(String original, @Nullable WebAddress originalLink, String collector,
                         @Nullable WebAddress collectorLink, WebAddress record) implements ReadModel {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notBlank(original, "original")
                .namedValueOrNull(originalLink, "originalLink")
                .notBlank(collector, "collector")
                .namedValueOrNull(collectorLink, "collectorLink")
                .webAddress(record, "record");
    }
}
