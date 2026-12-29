package com.naturalist.console.ecology;

import com.naturalist.vertebrates.VertebratesDomain;
import com.naturalist.vertebrates.VertebrateSpeciesName;
import java.util.Arrays;
import java.util.HashSet;
import com.naturalist.arachnids.ArachnidSpeciesName;
import com.naturalist.arachnids.ArachnidsDomain;
import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.EntityName;
import com.naturalist.ecology.journal.SharedPhotoReceiver;
import com.naturalist.insects.InsectSpeciesName;
import com.naturalist.insects.InsectsDomain;
import com.naturalist.plants.PlantSpeciesName;
import com.naturalist.plants.PlantsDomain;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Approving a shared photo hands it to the organism domain that keeps the organism: the context holds one
 * {@link SharedPhotoReceiver} per organism domain, and no two answer for the same domain.
 */
@SpringBootTest
class SharedPhotoReceiversWiringTest {

    @Autowired
    List<SharedPhotoReceiver> receivers;

    @Test
    void sharedPhotoReceivers_oneDomainEach() {
        assertThat(receivers)
                .extracting(receiver -> receiver.domain().value())
                .containsExactlyInAnyOrder(
                        new InsectsDomain().value(), new PlantsDomain().value(), new ArachnidsDomain().value(),
                        new VertebratesDomain().value());
    }

    @Test
    void ancestors_anInvalidOrMissingSubject_isLeftOut_andTheOthersAreAnswered() {
        Map<String, List<EntityName>> soundThenBroken = Map.of(
                new InsectsDomain().value(), List.of(InsectSpeciesName.of("apis-mellifera"), InsectSpeciesName.of("Not A Slug")),
                new PlantsDomain().value(), List.of(PlantSpeciesName.of("borago-officinalis"), PlantSpeciesName.of("Not A Slug")),
                new ArachnidsDomain().value(), List.of(ArachnidSpeciesName.of("araneus-diadematus"), ArachnidSpeciesName.of("Not A Slug")),
                new VertebratesDomain().value(), List.of(VertebrateSpeciesName.of("sceloporus-occidentalis"), VertebrateSpeciesName.of("Not A Slug")));

        assertThat(receivers).allSatisfy(receiver -> {
            List<EntityName> names = soundThenBroken.get(receiver.domain().value());
            EntityRef sound = new EntityRef(receiver.domain(), names.get(0));
            EntityRef broken = new EntityRef(receiver.domain(), names.get(1));

            assertThat(receiver.ancestors(new HashSet<>(Arrays.asList(sound, broken, null)))).containsOnlyKeys(sound);
        });
    }
}
