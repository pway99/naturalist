package com.naturalist.arachnids.catalog;

import com.naturalist.arachnids.ArachnidFamilyName;
import com.naturalist.arachnids.ArachnidGenusName;
import com.naturalist.arachnids.ArachnidOrderName;
import com.naturalist.arachnids.ArachnidSpeciesName;
import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.EntityName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Every arachnids-owned {@code EntityName} type must resolve to a route the controller serves. */
class ArachnidsLinkerTest {

    // The linker only switches on ref.name(); the domain is irrelevant here.
    private record TestDomain() implements DomainId {
        @Override
        public String value() {
            return "arachnids";
        }
    }

    private final ArachnidsLinker linker = new ArachnidsLinker();

    private String link(EntityName name) {
        return linker.linkFor(new EntityRef(new TestDomain(), name));
    }

    @Test
    void linksSpeciesToSpeciesDetail() {
        assertThat(link(ArachnidSpeciesName.of("misumessus-oblongus"))).isEqualTo("/arachnids/misumessus-oblongus");
    }

    @Test
    void linksGenusToGenusDetail() {
        assertThat(link(ArachnidGenusName.of("misumessus"))).isEqualTo("/arachnids/genera/misumessus");
    }

    @Test
    void linksFamilyToFamilyDetail() {
        assertThat(link(ArachnidFamilyName.of("thomisidae"))).isEqualTo("/arachnids/families/thomisidae");
    }

    @Test
    void linksOrderToOrderDetail() {
        assertThat(link(ArachnidOrderName.of("araneae"))).isEqualTo("/arachnids/orders/araneae");
    }
}
