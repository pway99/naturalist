package com.naturalist.console.ecology;

import com.naturalist.arachnids.ArachnidsDomain;
import com.naturalist.ecology.journal.SharedPhotoReceiver;
import com.naturalist.insects.InsectsDomain;
import com.naturalist.plants.PlantsDomain;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;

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
                        new InsectsDomain().value(), new PlantsDomain().value(), new ArachnidsDomain().value());
    }
}
