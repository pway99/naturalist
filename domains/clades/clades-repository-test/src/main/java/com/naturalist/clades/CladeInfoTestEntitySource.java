package com.naturalist.clades;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.TestEntitySource;
import com.naturalist.data.UniqueConstraint;
import com.naturalist.exception.UniqueConstraintException;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;

import java.util.List;
import java.util.function.Function;

/**
 * The curated clades: bookmarks on EOL's tree and the published groups between its rungs. A clade names only EOL
 * page ids, another system's, so this source declares no foreign key. It holds one bookmark per EOL node, as the
 * rdbms schema does.
 */
public class CladeInfoTestEntitySource extends TestEntitySource<CladeName, CladeInfo> {

    private static final Observer observer = Observer.forClass(CladeInfoTestEntitySource.class);

    public CladeInfoTestEntitySource(NaturalistDatabase database) {
        super(database);
        loadFile("clades/clades.json");
    }

    /** One bookmark per EOL node, as the rdbms partial unique index holds it; a between-rungs clade is not checked. */
    @Override
    protected List<UniqueConstraint<CladeInfo>> uniqueConstraints() {
        return List.of(new UniqueConstraint<>() {
            @Override
            public String name() {
                return "eolNode";
            }

            @Override
            public Function<CladeInfo, ?> valueFunction() {
                return info -> info.placement() instanceof CladeInfo.OnEol bookmark ? bookmark.node() : null;
            }
        });
    }

    /** A clade is never saved over another clade's bookmark: refused, as the rdbms index refuses it. */
    @Override
    protected CladeInfo withKey(CladeInfo entity, CladeName key) {
        MethodObserver methodObserver = observer.forMethod("withKey");
        methodObserver.arguments(i -> i
                .namedEntity(entity, "entity")
                .entityName(key, "key"))
                .throwWhenInvalid();
        methodObserver.refused("uniqueBookmark")
                .throwWhenInvalid(() -> new UniqueConstraintException(entity, "eolNode", entity.placement().nodes()));
        return entity; // unreachable: a refused decision always throws
    }
}
