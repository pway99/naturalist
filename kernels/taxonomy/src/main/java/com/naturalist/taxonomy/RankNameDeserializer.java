package com.naturalist.taxonomy;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonNode;
import com.naturalist.ddd.Enums;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.io.IOException;

/**
 * Reads a {@code {"rank":…,"value":…}} object and rebuilds the typed permit via the
 * {@link RankNameReconstructor} injected on the mapper. Fails loudly if no reconstructor
 * was registered — a mapper reading observation JSON must supply one. That is a wiring defect,
 * so the reconstructor is looked up as optional (Jackson answers null rather than failing inside
 * its own lookup) and the missing one is refused with a count at {@code ERROR} by
 * {@code throwWhenInvalid()}. The node's fields are its
 * arguments (B2), and the lookup follows C1: a missing or stale {@code rank}, or a {@code value}
 * that is not a slug, is counted at {@code WARN} and answered {@code null}. Every record holding a
 * {@link RankName} requires one, so its {@code invariants()} refuse the null for the consumer
 * that reads it (J4).
 */
public class RankNameDeserializer extends JsonDeserializer<RankName> {
    @Override
    public @Nullable RankName deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
        MethodObserver methodObserver = observer.forMethod("deserialize");
        JsonNode node = p.readValueAsTree();
        String rankText = node.path("rank").asText(null);
        String slug = node.path("value").asText(null);
        if (methodObserver.arguments(i -> i
                .notBlank(rankText, "rank")
                .enumValue(rankText, LinealRank.class, "rank")
                .kebabFormat(slug, "value"))
                .observe(Level.WARN)
                .isNotValid()) {
            return null;
        }
        // Optional lookup: a mapper with no reconstructor answers null here instead of failing
        // inside Jackson, so the wiring defect reaches the counted refusal below.
        Object injected = ctxt.findInjectableValue(
                RankNameReconstructor.class.getName(), null, null, Boolean.TRUE, null);
        methodObserver.state(s -> s
                .isTrue(injected instanceof RankNameReconstructor, "rankNameReconstructor"))
                .throwWhenInvalid();
        return ((RankNameReconstructor) injected)
                .reconstruct(slug, Enums.named(LinealRank.class, rankText));
    }

    private static final Observer observer = Observer.forClass(RankNameDeserializer.class);
}
