package com.naturalist.authority.eol.hierarchy;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.data.TestEntitySourceTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class EolTaxonTestEntitySourceTest
        extends TestEntitySourceTest<EolTaxonName, EolTaxon, EolTaxonTestEntitySource> {

    @RegisterExtension
    private final NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Test
    void everyTaxonButLifeHasAParentInTheFile() {
        EolTaxonTestEntitySource source = nte.getNamed(EolTaxonTestEntitySource.class);
        Set<EolTaxonName> names = source.entityStream().map(EolTaxon::name).collect(Collectors.toSet());
        List<EolTaxon> orphans = source.entityStream()
                .filter(t -> t.parent() != null)
                .filter(t -> !names.contains(t.parent()))
                .toList();
        assertThat(orphans).isEmpty();
    }

    @Test
    void lifeIsTheOnlyRoot() {
        EolTaxonTestEntitySource source = nte.getNamed(EolTaxonTestEntitySource.class);
        List<EolTaxonName> roots = source.entityStream()
                .filter(t -> t.parent() == null)
                .map(EolTaxon::name)
                .toList();
        assertThat(roots).containsExactly(TestEolHierarchyIdentifiers.Taxa.Life.name);
    }

    @Test
    void pageIdsAreUnique() {
        EolTaxonTestEntitySource source = nte.getNamed(EolTaxonTestEntitySource.class);
        List<EolPageId> pages = source.entityStream()
                .map(EolTaxon::pageId)
                .filter(pageId -> pageId != null)
                .toList();
        assertThat(pages).doesNotHaveDuplicates();
    }

    /** Every page id clades.json places on or between rungs of the EOL tree (copied; this module must not read clades). */
    private static final List<String> CLADE_PAGE_IDS = List.of(
            "1", "164", "165", "282", "283", "284", "344", "413", "462", "539", "676", "679", "744", "747", "854",
            "884", "4075", "4188", "4199", "4205", "4207", "4276", "4300", "4311", "4385", "4430", "95037", "733739",
            "733824", "2515513", "2908256", "3016961", "6349111", "8772139", "42430800", "46807741", "46947847",
            "47105706", "47107716", "47107717", "47127779");

    @Test
    void everyCladePageIdIsInTheSlice() {
        EolTaxonTestEntitySource source = nte.getNamed(EolTaxonTestEntitySource.class);
        Set<EolPageId> pages = source.entityStream()
                .map(EolTaxon::pageId)
                .filter(pageId -> pageId != null)
                .collect(Collectors.toSet());
        List<String> absent = CLADE_PAGE_IDS.stream()
                .filter(id -> !pages.contains(EolPageId.of(id)))
                .toList();
        assertThat(absent).isEmpty();
    }
}
