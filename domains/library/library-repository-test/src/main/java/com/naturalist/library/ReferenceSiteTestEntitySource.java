package com.naturalist.library;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.TestEntitySource;
import com.naturalist.data.UniqueConstraint;
import com.naturalist.observability.Observer;

import java.util.List;
import java.util.function.Function;

public class ReferenceSiteTestEntitySource extends TestEntitySource<ReferenceSiteId, ReferenceSite> {

    private static final Observer observer = Observer.forClass(ReferenceSiteTestEntitySource.class);

    public ReferenceSiteTestEntitySource(NaturalistDatabase database) {
        super(database);
        loadFile("library/reference-sites.json");
    }

    /** One site per host, as {@code reference_site.host} is UNIQUE. */
    @Override
    protected List<UniqueConstraint<ReferenceSite>> uniqueConstraints() {
        return List.of(
                new UniqueConstraint<>() {
                    @Override
                    public String name() {
                        return "host";
                    }

                    @Override
                    public Function<ReferenceSite, ?> valueFunction() {
                        return ReferenceSite::host;
                    }
                });
    }

    /** A saved site whose host is already listed keeps the listed site's id. */
    @Override
    protected ReferenceSite withKey(ReferenceSite site, ReferenceSiteId key) {
        observer.arguments("withKey", i -> i
                .namedEntity(site, "site")
                .entityId(key, "key"))
                .throwWhenInvalid();
        return new ReferenceSite(key, site.host());
    }
}
