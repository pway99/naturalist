package com.naturalist.vision;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.ddd.Named;
import com.naturalist.observability.Constraints;

import java.util.function.Consumer;

/**
 * One organism {@link VisionServiceMock} can identify, to species, when the prompt holds the target's words. It holds the
 * names alone: the mock generates the rest of the reply.
 *
 * @param pageId    the organism's EOL page, the identifier it shares with EOL's mock hierarchy and the organism
 *                  catalogues
 * @param target    the words a naturalist points it out with; no two sightings share them
 * @param className the class the model names, which EOL may overrule
 * @param species   the full binomial
 */
public record CataloguedSighting(
        EolPageId pageId,
        String target,
        String kingdom,
        String className,
        String order,
        String family,
        String genus,
        String species,
        String commonName
) implements Named<EolPageId> {

    @Override
    public EolPageId key() {
        return pageId;
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .namedValue(pageId, "pageId")
                .notBlank(target, "target")
                .notBlank(kingdom, "kingdom")
                .notBlank(className, "className")
                .notBlank(order, "order")
                .notBlank(family, "family")
                .notBlank(genus, "genus")
                .notBlank(species, "species")
                .notBlank(commonName, "commonName");
    }
}
