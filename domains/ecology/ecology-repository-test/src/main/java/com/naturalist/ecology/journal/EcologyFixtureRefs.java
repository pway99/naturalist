package com.naturalist.ecology.journal;

import com.naturalist.catalog.EntityRef;
import com.naturalist.insects.InsectSpeciesName;
import com.naturalist.insects.InsectsDomain;
import com.naturalist.plants.PlantSpeciesName;
import com.naturalist.plants.PlantsDomain;

/** The catalogue entries the ecology journal fixtures name, as the references a participant carries. */
final class EcologyFixtureRefs {

    static final EntityRef PIPEVINE_SWALLOWTAIL =
            new EntityRef(new InsectsDomain(), InsectSpeciesName.of("battus-philenor"));
    static final EntityRef HONEY_BEE =
            new EntityRef(new InsectsDomain(), InsectSpeciesName.of("apis-mellifera"));
    static final EntityRef CALIFORNIA_PIPEVINE =
            new EntityRef(new PlantsDomain(), PlantSpeciesName.of("aristolochia-californica"));
    static final EntityRef BORAGE =
            new EntityRef(new PlantsDomain(), PlantSpeciesName.of("borago-officinalis"));
    /** A real plant that no fixture entry names. */
    static final EntityRef WHITE_CLOVER =
            new EntityRef(new PlantsDomain(), PlantSpeciesName.of("trifolium-repens"));

    private EcologyFixtureRefs() {
    }
}
