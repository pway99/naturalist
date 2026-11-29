package com.naturalist.plants;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.NamedValues;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Data assertions over the order and family catalogs — the top two rungs.
 * <p>
 * The FK constraint on {@link PlantFamilyTestEntitySource} already refuses to load a
 * family whose order is missing. These assertions stay because they name the rule and
 * fail with a message listing every gap, where the constraint failure names only the
 * first one it hits.
 */
class PlantFamilyCatalogDataTest {

    @RegisterExtension
    private final NaturalistTestExtension nte = NaturalistTestExtension.create();

    private List<PlantOrder> orders() {
        return nte.getNamed(PlantOrderTestEntitySource.class).entityStream().toList();
    }

    private List<PlantFamily> families() {
        return nte.getNamed(PlantFamilyTestEntitySource.class).entityStream().toList();
    }

    @Test
    void everyFamilyResolvesToACataloguedOrder() {
        Set<String> orderSlugs = orders().stream()
                .map(o -> NamedValues.value(o.name()))
                .collect(Collectors.toSet());

        assertThat(families())
                .allSatisfy(f -> assertThat(orderSlugs)
                        .as("family '%s' references order '%s'",
                                NamedValues.value(f.name()), NamedValues.value(f.orderName()))
                        .contains(NamedValues.value(f.orderName())));
    }

    @Test
    void everyOrderNameIsAValidSlug() {
        assertThat(orders())
                .allSatisfy(o -> assertThat(o.name().isValid())
                        .as("order slug '%s' must be lower-kebab-case", NamedValues.value(o.name()))
                        .isTrue());
    }

    @Test
    void orderSlugIsTheLowercasedOrderEpithet() {
        assertThat(orders())
                .allSatisfy(o -> assertThat(NamedValues.value(o.name()))
                        .as("order record '%s' should be slugged from its epithet '%s'",
                                NamedValues.value(o.name()), NamedValues.value(o.order()))
                        .isEqualTo(NamedValues.value(o.order()).toLowerCase(Locale.ROOT)));
    }

    @Test
    void everyCataloguedOrderHasAtLeastOneFamily() {
        // An order with no families is either a stale record or a family the catalog
        // has not authored yet. Both are data gaps worth naming.
        Set<String> referenced = families().stream()
                .map(f -> NamedValues.value(f.orderName()))
                .collect(Collectors.toSet());

        assertThat(orders())
                .allSatisfy(o -> assertThat(referenced)
                        .as("order '%s' has no families in the catalog", NamedValues.value(o.name()))
                        .contains(NamedValues.value(o.name())));
    }
}
