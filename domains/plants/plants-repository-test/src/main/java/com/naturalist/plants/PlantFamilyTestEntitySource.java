package com.naturalist.plants;

import com.naturalist.data.ForeignKeyConstraint;
import java.util.function.Function;
import com.naturalist.data.UniqueConstraint;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.TestEntitySource;

import java.util.List;

public class PlantFamilyTestEntitySource extends TestEntitySource<PlantFamilyName, PlantFamily> {

    public PlantFamilyTestEntitySource(NaturalistDatabase database) {
        super(database);
        loadFile("plants/plant-families.json");
    }

    @Override
    protected List<ForeignKeyConstraint<PlantFamily, ?>> foreignKeyConstraints() {
        return List.of(ForeignKeyConstraint.of(
                "orderName",
                PlantFamily::orderName,
                PlantOrderTestEntitySource.class));
    }

    /** A page names one family, as the rdbms unique index on plant_family.eol_page_id holds it; many ranks have none. */
    @Override
    protected List<UniqueConstraint<PlantFamily>> uniqueConstraints() {
        return List.of(new UniqueConstraint<>() {
            @Override
            public String name() {
                return "eolPage";
            }

            @Override
            public Function<PlantFamily, ?> valueFunction() {
                return PlantFamily::eolPage;
            }
        });
    }
}
