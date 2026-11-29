package com.naturalist.console.catalog;

import com.naturalist.catalog.EntityRef;
import com.naturalist.catalog.EntityRefLinker;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Objects;

/**
 * App-shell composite that walks every per-domain {@link EntityRefLinker}
 * Spring discovered and returns the first non-null URL. Returns {@code null}
 * when no linker recognises the ref, and for a null or invalid ref (counted once
 * here at {@code WARN}) — consumers render that as "no link"
 * (the panel drops the entry, the renderer falls back to plain text).
 * <p>
 * The walking order is registration order, which Spring derives from
 * component scan order. No linker should overlap another's name types; if a
 * future cross-cutting URL ever needs to win over a domain-local one, that
 * will be a deliberate {@code @Order}-annotated decision, not an
 * accident-of-scan-order one.
 */
@Component
@Primary
public class CompositeEntityRefLinker implements EntityRefLinker {

    private static final Observer observer = Observer.forClass(CompositeEntityRefLinker.class);

    private final List<EntityRefLinker> delegates;

    CompositeEntityRefLinker(List<EntityRefLinker> delegates) {
        this.delegates = Objects.requireNonNull(delegates, "delegates").stream()
                .filter(l -> l != this)
                .toList();
    }

    @Override
    public String linkFor(EntityRef ref) {
        // a bad ref is counted once here, not once per domain linker, and still answers "no link"
        if (observer.arguments("linkFor", i -> i.valueObject(ref, "ref")).observe(Level.WARN).isNotValid()) {
            return null;
        }
        for (EntityRefLinker delegate : delegates) {
            String url = delegate.linkFor(ref);
            if (url != null) {
                return url;
            }
        }
        return null;
    }
}
