package com.naturalist.vision;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.TestEntitySource;
import com.naturalist.data.UniqueConstraint;

import java.util.List;
import java.util.function.Function;

public class CataloguedSightingTestEntitySource extends TestEntitySource<EolPageId, CataloguedSighting> {

    public CataloguedSightingTestEntitySource(NaturalistDatabase database) {
        super(database);
        loadFile("vision/catalogued-sightings.json");
    }

    @Override
    protected List<UniqueConstraint<CataloguedSighting>> uniqueConstraints() {
        return List.of(new UniqueConstraint<>() {
            @Override
            public String name() {
                return "target";
            }

            @Override
            public Function<CataloguedSighting, ?> valueFunction() {
                return CataloguedSighting::target;
            }
        });
    }
}
