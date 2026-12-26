package com.naturalist.chemistry.catalog;

import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.chemistry.ChemistryDomain;
import com.naturalist.chemistry.product.ProductName;
import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class BackReferencesViewModelTest {

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    private final ChemistryLinker linker = new ChemistryLinker();

    @Test
    void groupsLinkableRefsByDomain() {
        DomainId chemistry = new ChemistryDomain();
        Map<DomainId, List<EntityRef>> grouped = Map.of(
                chemistry, List.of(new EntityRef(chemistry, ProductName.of("apiguard"))));

        BackReferencesViewModel model = BackReferencesViewModel.from(grouped, linker);

        assertThat(model.groups()).containsExactly(new BackReferencesViewModel.Group("Chemistry",
                List.of(new BackReferencesViewModel.Link("apiguard", "/chemistry/products/apiguard"))));
    }

    @Test
    void answersNoReferencesForMissingGroups() {
        assertThat(BackReferencesViewModel.from(null, linker).isEmpty()).isTrue();
    }

    @Test
    void answersNoReferencesForAMissingLinker() {
        DomainId chemistry = new ChemistryDomain();
        Map<DomainId, List<EntityRef>> grouped = Map.of(
                chemistry, List.of(new EntityRef(chemistry, ProductName.of("apiguard"))));

        assertThat(BackReferencesViewModel.from(grouped, null).isEmpty()).isTrue();
    }

    @Test
    void leavesOutAGroupWithNoRefList() {
        DomainId chemistry = new ChemistryDomain();
        Map<DomainId, List<EntityRef>> grouped = new HashMap<>();
        grouped.put(chemistry, null);

        assertThat(BackReferencesViewModel.from(grouped, linker).isEmpty()).isTrue();
    }

    @Test
    void leavesOutABadRef_andListsTheGroupsOthers() {
        DomainId chemistry = new ChemistryDomain();
        Map<DomainId, List<EntityRef>> grouped = Map.of(chemistry, List.of(
                new EntityRef(chemistry, ProductName.of("Not A Slug")), new EntityRef(chemistry, ProductName.of("apiguard"))));

        BackReferencesViewModel model = BackReferencesViewModel.from(grouped, linker);

        assertThat(model.groups()).singleElement().satisfies(group -> assertThat(group.links())
                .containsExactly(new BackReferencesViewModel.Link("apiguard", "/chemistry/products/apiguard")));
        assertThat(counts.violationsUnder("BackReferencesViewModel.from.ref")).isNotEmpty();
    }
}
