package com.naturalist.taxonomy;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonNode;
import com.naturalist.ddd.Enums;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;

import java.io.IOException;

/**
 * Reads a {@code {"rank":…,"value":…}} object and rebuilds the typed permit via the
 * {@link RankNameReconstructor} injected on the mapper. Fails loudly if no reconstructor
 * was registered — a mapper reading observation JSON must supply one. The node's fields are its
 * arguments (B2): a missing or stale {@code rank}, or a {@code value} that is not a slug, is refused
 * here with a count, since every record holding a {@link RankName} requires one (J4).
 */
public class RankNameDeserializer extends JsonDeserializer<RankName> {
    @Override
    public RankName deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
        MethodObserver methodObserver = observer.forMethod("deserialize");
        JsonNode node = p.readValueAsTree();
        String rankText = node.path("rank").asText(null);
        String slug = node.path("value").asText(null);
        methodObserver.arguments(i -> i
                .notBlank(rankText, "rank")
                .enumValue(rankText, LinealRank.class, "rank")
                .kebabFormat(slug, "value"))
                .throwWhenInvalid();
        Object injected = ctxt.findInjectableValue(
                RankNameReconstructor.class.getName(), null, null);
        methodObserver.state(s -> s
                .isTrue(injected instanceof RankNameReconstructor, "rankNameReconstructor"))
                .throwWhenInvalid();
        return ((RankNameReconstructor) injected)
                .reconstruct(slug, Enums.named(LinealRank.class, rankText));
    }

    private static final Observer observer = Observer.forClass(RankNameDeserializer.class);
}
