package com.naturalist.identification;

import com.naturalist.authority.eol.hierarchy.EolProposedLineage;
import com.naturalist.ddd.ValueObject;
import com.naturalist.ddd.WebAddress;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Constraints;
import com.naturalist.observation.Identification;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * What the vision model proposed for a photo, before EOL placed it: its lineage from kingdom down, the
 * rank it identified to, and its description of the subject.
 *
 * <p>{@code extrasJson} is keyed by {@link ReceiverExtras#key()} and holds each block the model filled as
 * raw JSON object text. {@code confidence} is a wrapper so a reply parsed without one arrives as
 * null; a missing confidence is refused by {@link #invariants()}, as {@link Identification} requires one.
 */
public record ProposedAnswer(
        EolProposedLineage lineage,
        String identifiedRank,
        String commonName,
        Description description,
        List<String> features,
        Double confidence,
        String evidence,
        List<Identification.Candidate> alternatives,
        @Nullable String sightingNotes,
        @Nullable WebAddress referenceUrl,
        @Nullable String routingNote,
        Map<String, String> extrasJson
) implements ValueObject {

    /** The ranks a proposal may identify to. */
    public static final Set<String> IDENTIFIABLE_RANKS = Set.of("ORDER", "FAMILY", "GENUS", "SPECIES");

    /** The vision summary an observation keeps: confidence, evidence and the runners-up. */
    public Identification toIdentification() {
        return new Identification(confidence, evidence, alternatives);
    }

    private boolean identifiable() {
        return identifiedRank != null && IDENTIFIABLE_RANKS.contains(identifiedRank);
    }

    /** True when the lineage names the rank the proposal identified to. */
    private boolean lineageNamesIdentifiedRank() {
        if (lineage == null || !identifiable()) {
            return true;
        }
        String named = switch (identifiedRank) {
            case "ORDER" -> lineage.order();
            case "FAMILY" -> lineage.family();
            case "GENUS" -> lineage.genus();
            default -> lineage.species();
        };
        return StringUtils.isNotBlank(named);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .valueObject(lineage, "lineage")
                .isTrue(identifiable(), "identifiedRank")
                .isTrue(lineageNamesIdentifiedRank(), "lineageNamesIdentifiedRank")
                .notNull(commonName, "commonName")
                .valueObject(description, "description")
                .notNull(features, "features")
                .whenNotNull(features, c -> c.noNullElements(features, "features"))
                .inRange(confidence, 0.0, 1.0, "confidence")
                .notBlank(evidence, "evidence")
                .valueObjectCollection(this, ProposedAnswer::alternatives, "alternatives")
                .namedValueOrNull(referenceUrl, "referenceUrl")
                .notNull(extrasJson, "extrasJson");
    }
}
