package com.naturalist.library;

import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;

import java.util.function.Consumer;

/**
 * Persistence view of {@link ReferenceSite}, a surrogate-UUID entity. The uuid {@code id} travels as text and is cast to
 * uuid in SQL ({@code ::uuid}).
 */
@DboSchema(table = "reference_site", primaryKey = "id", entity = ReferenceSite.class)
final class ReferenceSiteDbo implements Dbo {
    private static final Observer observer = Observer.forClass(ReferenceSiteDbo.class);

    String id;
    String host;

    static ReferenceSiteDbo from(ReferenceSite site) {
        observer.arguments("from", i -> i
                .namedEntity(site, "site"))
                .throwWhenInvalid();
        ReferenceSiteDbo d = new ReferenceSiteDbo();
        d.id = NamedValues.value(site.id()).toString();
        d.host = NamedValues.value(site.host());
        return d;
    }

    ReferenceSite toEntity() {
        observer.state("toEntity", s -> s.observable(this, "row")).observe(Level.WARN);
        return new ReferenceSite(
                // text that is not a UUID reads as null: the site is invalid and its consumer decides
                NamedValues.read(ReferenceSiteId.class, id),
                ReferenceSiteHost.of(host));
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .notBlank(id, "id")
                .notBlank(host, "host")
                .maxLength(host, ReferenceSiteHost.MAX_LENGTH, "host");
    }
}
