package com.naturalist.authority.eol.hierarchy;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.hierarchy.EolFinding.Kind;
import com.naturalist.authority.eol.hierarchy.EolNameMatch.Via;
import com.naturalist.authority.eol.hierarchy.TestEolHierarchyIdentifiers.PageIds;
import com.naturalist.authority.eol.hierarchy.TestEolHierarchyIdentifiers.Releases;
import com.naturalist.authority.eol.hierarchy.TestEolHierarchyIdentifiers.Synonyms;
import com.naturalist.authority.eol.hierarchy.TestEolHierarchyIdentifiers.Taxa;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.LinkedHashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

class EolHierarchyQueryImplTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    EolHierarchyQuery query;

    @Test
    void releaseStatus_beforeAnyCheck_isNotYetChecked() {
        EolReleaseStatus status = query.releaseStatus().status();

        assertThat(status.verdict()).isEqualTo(EolReleaseStatus.Verdict.UNKNOWN);
        assertThat(status.published()).isNull();
        assertThat(status.lastSuccessAt()).isNull();
    }

    @Test
    void lineage_byPageId_apisMellifera_rootFirst() {
        Optional<EolLineage> lineage = query.taxa().lineage(PageIds.ApisMellifera);

        assertThat(lineage).isPresent();
        List<EolLineage.Step> steps = lineage.get().steps();
        assertThat(steps.getFirst().canonicalName()).isEqualTo("Life");
        assertThat(steps.getLast().pageId()).isEqualTo(PageIds.ApisMellifera);
        assertThat(steps.getLast().taxon()).isEqualTo(Taxa.ApisMellifera.name);
    }

    @Test
    void lineages_skipsUnknown_andMatchesSingleLineage() {
        Map<EolPageId, EolLineage> lineages = query.taxa().lineages(
                Set.of(PageIds.ApisMellifera, PageIds.NotFound, PageIds.Araneae));

        assertThat(lineages).containsOnlyKeys(PageIds.ApisMellifera, PageIds.Araneae);
        assertThat(Optional.of(lineages.get(PageIds.ApisMellifera))).isEqualTo(query.taxa().lineage(PageIds.ApisMellifera));
        assertThat(Optional.of(lineages.get(PageIds.Araneae))).isEqualTo(query.taxa().lineage(PageIds.Araneae));
    }

    @Test
    void lineages_rejectsNull() {
        assertThatThrownBy(() -> query.taxa().lineages(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("pageIds");
    }

    @Test
    void lineage_byName_apisMellifera_rootFirst() {
        Optional<EolLineage> lineage = query.taxa().lineage(Taxa.ApisMellifera.name);

        assertThat(lineage).isPresent();
        assertThat(lineage.get().steps().getFirst().taxon()).isEqualTo(Taxa.Life.name);
        assertThat(lineage.get().steps().getLast().taxon()).isEqualTo(Taxa.ApisMellifera.name);
    }

    @Test
    void lineage_byPageId_notFound_isEmpty() {
        assertThat(query.taxa().lineage(PageIds.NotFound)).isEmpty();
    }

    @Test
    void lineage_byName_notFound_isEmpty() {
        assertThat(query.taxa().lineage(Taxa.NotFound.name)).isEmpty();
    }

    @Test
    void lineage_rejectsNull() {
        assertThatThrownBy(() -> query.taxa().lineage((EolPageId) null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("pageId");
    }

    @Test
    void children_byPageId_ofUnknownPage_isEmptyPage() {
        Page<EolTaxon> page = query.taxa().children(PageIds.NotFound, PageRequest.first(10));

        assertThat(page.content()).isEmpty();
    }

    @Test
    void children_byPageId_ofDanaus_isItsSpecies() {
        EolPageId danausPage = query.taxa().getByName(Taxa.Danaus.name).orElseThrow().pageId();

        Page<EolTaxon> page = query.taxa().children(danausPage, PageRequest.first(10));

        assertThat(page.content()).hasSize(5)
                .allSatisfy(child -> assertThat(child.parent()).isEqualTo(Taxa.Danaus.name));
    }

    @Test
    void childCounts_aPageNotInTheHierarchy_isAbsent() {
        assertThat(query.taxa().childCounts(Set.of(PageIds.NotFound))).isEmpty();
    }

    @Test
    void childCounts_rejectsNull() {
        assertThatThrownBy(() -> query.taxa().childCounts(null)).isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void childCounts_empty_isEmpty() {
        assertThat(query.taxa().childCounts(Set.of())).isEmpty();
    }

    @Test
    void childCounts_twoPages_areAnsweredTogetherAsEachIsAlone_andAPageNotInTheHierarchyIsAbsent() {
        EolPageId danausPage = query.taxa().getByName(Taxa.Danaus.name).orElseThrow().pageId();

        Map<EolPageId, Integer> counts = query.taxa().childCounts(Set.of(danausPage, PageIds.ApisMellifera,
                PageIds.NotFound));

        assertThat(counts).containsOnlyKeys(danausPage, PageIds.ApisMellifera);
        assertThat(counts.get(danausPage)).isEqualTo(5);
        assertThat(counts.get(PageIds.ApisMellifera)).isEqualTo(query.taxa().children(PageIds.ApisMellifera,
                PageRequest.first(100)).content().size());
    }

    @Test
    void childCounts_danausPage_isFive() {
        EolPageId danausPage = query.taxa().getByName(Taxa.Danaus.name).orElseThrow().pageId();

        assertThat(query.taxa().childCounts(Set.of(danausPage))).containsEntry(danausPage, 5);
    }

    @Test
    void children_byName_ofDanaus_isSortedByCanonicalName() {
        Page<EolTaxon> page = query.taxa().children(Taxa.Danaus.name, PageRequest.first(10));

        assertThat(page.content()).extracting(EolTaxon::canonicalName).isSorted().hasSize(5);
    }

    @Test
    void byPageId_apisMellifera_isFound() {
        assertThat(query.taxa().byPageId(PageIds.ApisMellifera))
                .map(EolTaxon::name).contains(Taxa.ApisMellifera.name);
    }

    @Test
    void byPageIds_skipsUnknownPageIds() {
        assertThat(query.taxa().byPageIds(Set.of(PageIds.ApisMellifera, PageIds.NotFound)).stream().toList())
                .extracting(EolTaxon::name).containsExactly(Taxa.ApisMellifera.name);
    }

    @Test
    void byPageIds_rejectsNull() {
        assertThatThrownBy(() -> query.taxa().byPageIds(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("pageIds");
    }

    @Test
    void matching_animalia_reachesMetazoaViaSynonym() {
        List<EolNameMatch> matches = matches(EolSearchName.of("Animalia"), null);

        assertThat(matches).hasSize(1);
        EolNameMatch match = matches.getFirst();
        assertThat(match.via()).isEqualTo(Via.SYNONYM);
        assertThat(match.synonym().name()).isEqualTo(Synonyms.Animalia.name);
        assertThat(match.accepted().name()).isEqualTo(Taxa.Metazoa.name);
    }

    @Test
    void matching_metazoa_isAcceptedName() {
        List<EolNameMatch> matches = matches(EolSearchName.of("Metazoa"), null);

        assertThat(matches).hasSize(1);
        EolNameMatch match = matches.getFirst();
        assertThat(match.via()).isEqualTo(Via.ACCEPTED_NAME);
        assertThat(match.synonym()).isNull();
        assertThat(match.accepted().name()).isEqualTo(Taxa.Metazoa.name);
    }

    @Test
    void matching_acceptedAndSynonymBothMatch_listsTaxonOnce() {
        // "Morus" is two accepted genera and also a synonym of the plant one.
        List<EolNameMatch> matches = matches(EolSearchName.of("Morus"), null);

        assertThat(matches).extracting(match -> match.accepted().name())
                .containsExactlyInAnyOrder(Taxa.HomonymPlant.name, Taxa.HomonymAnimal.name);
        assertThat(matches).extracting(EolNameMatch::via).containsOnly(Via.ACCEPTED_NAME);
    }

    @Test
    void matching_synonymOfNoAcceptedMatch_followsToItsAcceptedTaxon() {
        List<EolNameMatch> matches = matches(EolSearchName.of("Apis cerifera"), null);

        assertThat(matches).hasSize(1);
        EolNameMatch match = matches.getFirst();
        assertThat(match.via()).isEqualTo(Via.SYNONYM);
        assertThat(match.accepted().name()).isEqualTo(Taxa.ApisMellifera.name);
    }

    @Test
    void matching_withSubgenusInParentheses_findsSpecies() {
        List<EolNameMatch> matches = matches(EolSearchName.of("Danaus (Anosia) plexippus"), null);

        assertThat(matches).extracting(match -> match.accepted().name())
                .containsExactly(Taxa.DanausPlexippus.name);
    }

    @Test
    void matching_withRankMarker_findsSpecies() {
        List<EolNameMatch> matches = matches(EolSearchName.of("Apis mellifera subsp."), null);

        assertThat(matches).extracting(match -> match.accepted().name())
                .containsExactly(Taxa.ApisMellifera.name);
    }

    @Test
    void matching_withDiacritics_findsTaxon() {
        List<EolNameMatch> matches = matches(EolSearchName.of("Dánaus plexippus"), null);

        assertThat(matches).extracting(match -> match.accepted().name())
                .containsExactly(Taxa.DanausPlexippus.name);
    }

    @Test
    void matching_homonym_returnsBothKingdoms() {
        List<EolNameMatch> matches = matches(EolSearchName.of("Morus"), null);

        assertThat(matches).extracting(match -> match.accepted().name())
                .containsExactlyInAnyOrder(Taxa.HomonymPlant.name, Taxa.HomonymAnimal.name);
    }

    @Test
    void matching_rankThatNoneHas_isEmpty() {
        assertThat(matches(EolSearchName.of("Morus"), EolRank.of("species"))).isEmpty();
    }

    @Test
    void matching_unknownName_isEmpty() {
        assertThat(matches(EolSearchName.of("Nonexistentia fictiva"), null)).isEmpty();
    }

    @Test
    void matching_rejectsNullName() {
        assertThatThrownBy(() -> query.taxa().matching(null, null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("name");
    }

    @Test
    void pageFor_aNameOfOneTaxon_isItsPage() {
        assertThat(query.taxa().pageFor(EolSearchName.of("Apis mellifera"))).contains(PageIds.ApisMellifera);
    }

    @Test
    void pageFor_aSynonym_isItsAcceptedTaxonsPage() {
        assertThat(query.taxa().pageFor(EolSearchName.of("Animalia"))).contains(PageIds.Metazoa);
    }

    @Test
    void pageFor_aHomonym_isEmpty() {
        assertThat(query.taxa().pageFor(EolSearchName.of("Morus"))).isEmpty();
    }

    @Test
    void pageFor_anUnknownName_isEmpty() {
        assertThat(query.taxa().pageFor(EolSearchName.of("Unobtainiidae"))).isEmpty();
    }

    @Test
    void pageFor_null_isRefused() {
        assertThatThrownBy(() -> query.taxa().pageFor(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("name");
    }

    @Test
    void forTaxon_metazoa_pagesSynonyms() {
        Page<EolSynonym> page = query.synonyms().forTaxon(Taxa.Metazoa.name, PageRequest.first(10));

        assertThat(page.content()).extracting(EolSynonym::name).containsExactly(Synonyms.Animalia.name);
    }

    @Test
    void forTaxon_rejectsNullTaxon() {
        assertThatThrownBy(() -> query.synonyms().forTaxon(null, PageRequest.first(10)))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("taxon");
    }

    @Test
    void current_isDh32() {
        assertThat(query.releases().current()).map(EolHierarchyRelease::name).contains(Releases.Dh32.name);
    }

    @Test
    void place_apisMellifera_allAccepted() {
        EolPlacement placement = query.taxa().place(new EolProposedLineage(
                "Animalia", "Insecta", "Hymenoptera", "Apidae", "Apis", "Apis mellifera"));

        assertThat(placement.placed()).extracting(EolTaxon::name).isEqualTo(Taxa.ApisMellifera.name);
        assertThat(placement.release()).isEqualTo(Releases.Dh32.name);
        assertThat(placement.lineageContains("Insecta")).isTrue();
        assertThat(placement.findings()).extracting(EolFinding::rank, EolFinding::kind).containsExactly(
                tuple(EolRank.of("kingdom"), Kind.SYNONYM),
                tuple(EolRank.of("class"), Kind.ACCEPTED),
                tuple(EolRank.of("order"), Kind.ACCEPTED),
                tuple(EolRank.of("family"), Kind.ACCEPTED),
                tuple(EolRank.of("genus"), Kind.ACCEPTED),
                tuple(EolRank.of("species"), Kind.ACCEPTED));
        assertThat(placement.findings().getFirst().resolved()).isEqualTo(Taxa.Metazoa.name);
        assertThat(placement.findings().getLast().resolved()).isEqualTo(Taxa.ApisMellifera.name);
    }

    /** The gate armed by {@link NaturalistTestExtension} fails this test if one place call repeats any select. */
    @Test
    void place_apisMellifera_selectsBounded() {
        EolPlacement placement = query.taxa().place(new EolProposedLineage(
                "Animalia", "Insecta", "Hymenoptera", "Apidae", "Apis", "Apis mellifera"));

        assertThat(placement.isPlaced()).isTrue();
    }

    @Test
    void place_spiderCalledInsect_placesInArachnida() {
        EolPlacement placement = query.taxa().place(new EolProposedLineage(
                null, "Insecta", "Araneae", "Thomisidae", null, "Misumena vatia"));

        assertThat(placement.placed()).extracting(EolTaxon::name).isEqualTo(Taxa.MisumenaVatia.name);
        assertThat(placement.findings()).filteredOn(finding -> finding.rank().equals(EolRank.of("class")))
                .singleElement()
                .extracting(EolFinding::kind).isEqualTo(Kind.DISAGREES);
        assertThat(placement.lineageContains("Arachnida")).isTrue();
        assertThat(placement.lineageContains("Insecta")).isFalse();
    }

    @Test
    void place_morusUnderPlantae_isMulberry() {
        EolPlacement placement = query.taxa().place(new EolProposedLineage(
                "Plantae", null, null, null, "Morus", null));

        assertThat(placement.placed()).extracting(EolTaxon::name).isEqualTo(Taxa.HomonymPlant.name);
    }

    @Test
    void place_morusUnderAves_isGannet() {
        EolPlacement placement = query.taxa().place(new EolProposedLineage(
                "Animalia", "Aves", null, null, "Morus", null));

        assertThat(placement.placed()).extracting(EolTaxon::name).isEqualTo(Taxa.HomonymAnimal.name);
    }

    @Test
    void place_unknownSpecies_placesGenus() {
        EolPlacement placement = query.taxa().place(new EolProposedLineage(
                null, null, null, null, "Danaus", "Danaus imaginarius"));

        assertThat(placement.placed()).extracting(EolTaxon::name).isEqualTo(Taxa.Danaus.name);
        assertThat(placement.findings()).filteredOn(finding -> finding.rank().equals(EolRank.of("species")))
                .singleElement()
                .extracting(EolFinding::kind).isEqualTo(Kind.UNKNOWN);
    }

    @Test
    void place_nothingKnown_isUnplaced() {
        EolPlacement placement = query.taxa().place(new EolProposedLineage(
                null, null, null, null, null, "Nonexistus nullus"));

        assertThat(placement.isPlaced()).isFalse();
        assertThat(placement.lineage()).isNull();
        assertThat(placement.findings()).extracting(EolFinding::kind).containsExactly(Kind.UNKNOWN);
    }

    @Test
    void place_morusAlone_isAmbiguous() {
        EolPlacement placement = query.taxa().place(new EolProposedLineage(
                null, null, null, null, "Morus", null));

        assertThat(placement.isPlaced()).isFalse();
        assertThat(placement.findings()).extracting(EolFinding::rank, EolFinding::kind)
                .containsExactly(tuple(EolRank.of("genus"), Kind.AMBIGUOUS));
    }

    /** DH records no rank for Reptilia; a name proposed at a rank still matches a taxon with none recorded. */
    @Test
    void place_unrankedTaxon_matchesAtProposedRank() {
        assertThat(matches(EolSearchName.of("Reptilia"), EolRank.of("class"))).isEmpty();

        EolPlacement placement = query.taxa().place(new EolProposedLineage(
                null, "Reptilia", null, null, null, null));

        assertThat(placement.placed()).extracting(EolTaxon::canonicalName, EolTaxon::rank)
                .containsExactly("Reptilia", null);
        assertThat(placement.findings()).extracting(EolFinding::kind).containsExactly(Kind.ACCEPTED);
    }

    @Test
    void place_inAReleaseAlreadyRead_landsTheSame_andReadsNoRelease() {
        EolProposedLineage bee = new EolProposedLineage(
                "Animalia", "Insecta", "Hymenoptera", "Apidae", "Apis", "Apis mellifera");
        EolPlacement expected = query.taxa().place(bee);
        EolHierarchyRelease release = query.releases().current().orElseThrow();
        int releaseReads = nte.getNamed(EolHierarchyReleaseTestEntitySource.class).reads();

        EolPlacement placement = query.taxa().place(bee, release);

        assertThat(placement).isEqualTo(expected);
        assertThat(nte.getNamed(EolHierarchyReleaseTestEntitySource.class).reads()).isEqualTo(releaseReads);
    }

    @Test
    void place_inAReleaseAlreadyRead_rejectsNull() {
        EolProposedLineage danaus = new EolProposedLineage(null, null, null, null, "Danaus", null);
        EolHierarchyRelease release = query.releases().current().orElseThrow();

        assertThatThrownBy(() -> query.taxa().place(null, release))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("proposed");
        assertThatThrownBy(() -> query.taxa().place(danaus, null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("release");
    }

    @Test
    void place_rejectsNull() {
        assertThatThrownBy(() -> query.taxa().place(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("proposed");
    }

    /**
     * Each proposal lands as {@code place} would land it alone, homonyms told apart by their own higher names; the
     * armed gate fails this test if the batch repeats any select.
     */
    @Test
    void placeAll_eachLandsAsAlone_inOneBoundedRead() {
        EolProposedLineage bee = new EolProposedLineage(
                "Animalia", "Insecta", "Hymenoptera", "Apidae", "Apis", "Apis mellifera");
        EolProposedLineage mulberry = new EolProposedLineage("Plantae", null, null, null, "Morus", null);
        EolProposedLineage gannet = new EolProposedLineage("Animalia", "Aves", null, null, "Morus", null);
        EolProposedLineage nothing = new EolProposedLineage(null, null, null, null, null, "Nonexistus nullus");

        EolHierarchyRelease release = query.releases().current().orElseThrow();

        Map<EolProposedLineage, EolPlacement> placements = query.taxa().placeAll(
                new LinkedHashSet<EolProposedLineage>(List.of(bee, mulberry, gannet, nothing)), release);

        assertThat(placements).containsOnlyKeys(bee, mulberry, gannet, nothing);
        assertThat(placements.get(bee).placed()).extracting(EolTaxon::name).isEqualTo(Taxa.ApisMellifera.name);
        assertThat(placements.get(mulberry).placed()).extracting(EolTaxon::name).isEqualTo(Taxa.HomonymPlant.name);
        assertThat(placements.get(gannet).placed()).extracting(EolTaxon::name).isEqualTo(Taxa.HomonymAnimal.name);
        assertThat(placements.get(nothing).isPlaced()).isFalse();
        assertThat(placements.get(bee).findings()).isEqualTo(query.taxa().place(bee).findings());
    }

    @Test
    void placeAll_landsAsPlaceAlone_andReadsNoRelease() {
        EolProposedLineage bee = new EolProposedLineage(
                "Animalia", "Insecta", "Hymenoptera", "Apidae", "Apis", "Apis mellifera");
        EolProposedLineage nothing = new EolProposedLineage(null, null, null, null, null, "Nonexistus nullus");
        Set<EolProposedLineage> proposed = Set.of(bee, nothing);
        Map<EolProposedLineage, EolPlacement> expected = Map.of(
                bee, query.taxa().place(bee), nothing, query.taxa().place(nothing));
        EolHierarchyRelease release = query.releases().current().orElseThrow();
        int releaseReads = nte.getNamed(EolHierarchyReleaseTestEntitySource.class).reads();

        Map<EolProposedLineage, EolPlacement> placements = query.taxa().placeAll(proposed, release);

        assertThat(placements).isEqualTo(expected).containsOnlyKeys(bee, nothing);
        assertThat(nte.getNamed(EolHierarchyReleaseTestEntitySource.class).reads()).isEqualTo(releaseReads);
    }

    @Test
    void placeAll_none_isEmpty() {
        assertThat(query.taxa().placeAll(Set.of(), query.releases().current().orElseThrow())).isEmpty();
    }

    @Test
    void placeAll_rejectsNull() {
        EolProposedLineage danaus = new EolProposedLineage(null, null, null, null, "Danaus", null);
        EolHierarchyRelease release = query.releases().current().orElseThrow();

        assertThatThrownBy(() -> query.taxa().placeAll(null, release))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("proposed");
        assertThatThrownBy(() -> query.taxa().placeAll(Set.of(danaus), null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("release");
    }

    /** Routing finds a receiver's anchor in a placed lineage by page id; each anchor must carry one. */
    @Test
    void place_anchorsCarryPageIds() {
        assertThat(query.taxa().byPageId(PageIds.Insecta)).map(EolTaxon::canonicalName).contains("Insecta");
        assertThat(query.taxa().byPageId(PageIds.Arachnida)).map(EolTaxon::canonicalName).contains("Arachnida");
        assertThat(query.taxa().byPageId(PageIds.Archaeplastida)).map(EolTaxon::name).contains(Taxa.Archaeplastida.name);
    }

    private List<EolNameMatch> matches(EolSearchName name, EolRank rank) {
        return query.taxa().matching(name, rank).stream().toList();
    }
}
