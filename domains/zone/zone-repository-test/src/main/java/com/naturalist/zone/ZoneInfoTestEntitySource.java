package com.naturalist.zone;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.TestEntitySource;
import com.naturalist.data.UniqueConstraint;
import com.naturalist.ddd.NamedValues;

import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/**
 * Test data source for {@link ZoneInfo} — the two beds the garden plants and soil samples: the in-ground
 * back yard bed and the raised Box 1, both Patrick's and shared with everyone, and Delia's private pond. Backing catalog: {@code zone/zone-info.json}.
 */
public class ZoneInfoTestEntitySource extends TestEntitySource<ZoneId, ZoneInfo> {

    public ZoneInfoTestEntitySource(NaturalistDatabase database) {
        super(database);
        loadFile("zone/zone-info.json");
    }

    /** A name is unique per owner whatever its case, as the rdbms unique index on {@code (owner_name, lower(name))} holds it. */
    @Override
    protected List<UniqueConstraint<ZoneInfo>> uniqueConstraints() {
        return List.of(new UniqueConstraint<>() {
            @Override
            public String name() {
                return "owner+name";
            }

            @Override
            public Function<ZoneInfo, ?> valueFunction() {
                return zone -> NamedValues.value(zone.owner()) + ":" + NamedValues.value(zone.name()).toLowerCase(Locale.ROOT);
            }
        });
    }
}
