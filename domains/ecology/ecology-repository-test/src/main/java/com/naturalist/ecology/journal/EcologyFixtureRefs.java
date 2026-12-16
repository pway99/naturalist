package com.naturalist.ecology.journal;

import com.naturalist.arachnids.ArachnidSpeciesName;
import com.naturalist.arachnids.ArachnidsDomain;
import com.naturalist.catalog.EntityRef;
import com.naturalist.insects.InsectFamilyName;
import com.naturalist.insects.InsectGenusName;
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
    /** The pipevine swallowtail's genus: a "less sure" correction moves a sighting up to it. */
    static final EntityRef BATTUS = new EntityRef(new InsectsDomain(), InsectGenusName.of("battus"));
    /** The pipevine swallowtail's family. */
    static final EntityRef PAPILIONIDAE = new EntityRef(new InsectsDomain(), InsectFamilyName.of("papilionidae"));
    /** A spider: a correction may move an insect to another domain. */
    static final EntityRef YELLOW_GARDEN_SPIDER =
            new EntityRef(new ArachnidsDomain(), ArachnidSpeciesName.of("argiope-aurantia"));
    /** A real plant that no fixture entry names. */
    static final EntityRef WHITE_CLOVER =
            new EntityRef(new PlantsDomain(), PlantSpeciesName.of("trifolium-repens"));

    private EcologyFixtureRefs() {
    }
}
