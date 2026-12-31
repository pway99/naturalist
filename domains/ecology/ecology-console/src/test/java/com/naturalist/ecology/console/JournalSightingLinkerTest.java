package com.naturalist.ecology.console;

import com.naturalist.catalog.DisplayName;
import com.naturalist.catalog.EntityRef;
import com.naturalist.chemistry.compound.CompoundName;
import com.naturalist.chemistry.product.ProductName;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.insects.InsectGenusName;
import com.naturalist.insects.InsectsDomain;
import com.naturalist.plants.PlantSpeciesName;
import com.naturalist.plants.PlantsDomain;
import com.naturalist.plants.management.PlantProgramName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.assertj.core.api.Assertions.assertThat;

/** Where the relationship graph sends a naturalist who has seen an entry: the journal's form, or nowhere. */
class JournalSightingLinkerTest {

    @RegisterExtension
    static final NaturalistTestExtension DATABASE = JournalControllerTestConfig.DATABASE;

    private static final EntityRef BUCKEYE =
            new EntityRef(new PlantsDomain(), PlantSpeciesName.of("aesculus-californica"));

    private final JournalSightingLinker linker = new JournalSightingLinker(
            JournalControllerTestConfig.ECOLOGY.participantQuery(),
            JournalControllerTestConfig.ECOLOGY.participantRefCodec());

    @Test
    void aCataloguedOrganism_isTheFormsFirstParticipant() {
        assertThat(linker.linkFor(JournalControllerTestConfig.PIPEVINE_SWALLOWTAIL, DisplayName.of("Pipevine swallowtail"), true))
                .isEqualTo("/journal/sightings/new?organism=insects%7CSPECIES%7Cbattus-philenor");
        assertThat(linker.linkFor(new EntityRef(new InsectsDomain(), InsectGenusName.of("battus")), DisplayName.of("Battus"), true))
                .isEqualTo("/journal/sightings/new?organism=insects%7CGENUS%7Cbattus");
    }

    @Test
    void anUncataloguedOrganism_isNamedAsWhatToLookFor() {
        assertThat(linker.linkFor(BUCKEYE, DisplayName.of("Aesculus californica"), false))
                .isEqualTo("/journal/sightings/new?lookingFor=Aesculus+californica");
    }

    @Test
    void whatIsNoOrganism_cannotBeRecorded() {
        assertThat(linker.linkFor(new EntityRef(() -> "chemistry", CompoundName.of("thymol")), DisplayName.of("Thymol"), true)).isNull();
        assertThat(linker.linkFor(new EntityRef(() -> "chemistry", CompoundName.of("thymol")), DisplayName.of("Thymol"), false)).isNull();
        assertThat(linker.linkFor(new EntityRef(() -> "chemistry", ProductName.of("apiguard")), DisplayName.of("Apiguard"), true)).isNull();
        assertThat(linker.linkFor(new EntityRef(new PlantsDomain(), PlantProgramName.of("pipevine-larval-monitoring")),
                DisplayName.of("Larval monitoring"), true)).isNull();
    }

    @Test
    void aLabelLongerThanTheFormTakes_hasNoAddress_andIsCounted() {
        assertThat(linker.linkFor(BUCKEYE, DisplayName.of("a".repeat(120)), false)).isNotNull();
        assertThat(DATABASE.counts().violationsUnder("JournalSightingLinker.linkFor")).isEmpty();

        assertThat(linker.linkFor(BUCKEYE, DisplayName.of("a".repeat(121)), false)).isNull();

        assertThat(DATABASE.counts().violations("JournalSightingLinker.linkFor.label")).hasSize(1);
        assertThat(linker.linkFor(JournalControllerTestConfig.HONEY_BEE, DisplayName.of("a".repeat(121)), true))
                .as("a catalogued organism is sent by reference, whatever it is called").isNotNull();
    }

    @Test
    void aBrokenEntry_hasNoAddress_andIsCounted() {
        assertThat(linker.linkFor(null, DisplayName.of("Aesculus californica"), false)).isNull();

        assertThat(DATABASE.counts().violations("JournalSightingLinker.linkFor.ref")).hasSize(1);
    }
}
