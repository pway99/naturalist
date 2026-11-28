package com.naturalist.chemistry.catalog;

import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.chemistry.ChemistryDomain;
import com.naturalist.chemistry.product.ProductName;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class BackReferencesViewModelTest {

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
}
