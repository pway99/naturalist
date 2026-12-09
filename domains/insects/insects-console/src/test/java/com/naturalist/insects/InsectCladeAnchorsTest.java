package com.naturalist.insects;

import com.naturalist.clades.CladeName;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.insects.InsectCladeAnchors.Anchor;
import com.naturalist.insects.InsectCladeAnchors.LineageEntry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class InsectCladeAnchorsTest {

    private static final CladeName INSECTA = CladeName.of("insecta");

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Test
    void emptyLineageAnchorsAtInsectaWithNoGap() {
        Anchor anchor = InsectCladeAnchors.resolve(List.of());
        assertThat(anchor.clade()).isEqualTo(INSECTA);
        assertThat(anchor.gapLabel()).isNull();
    }

    @Test
    void missingLineageAnchorsAtInsectaWithNoGap_andIsCounted() {
        Anchor anchor = InsectCladeAnchors.resolve(null);
        assertThat(anchor.clade()).isEqualTo(INSECTA);
        assertThat(anchor.gapLabel()).isNull();
        assertThat(nte.counts().violations("InsectCladeAnchors.resolve.lineage")).hasSize(1);
    }

    @Test
    void placedOrderResolvesToItsCladeWithNoGap() {
        Anchor anchor = InsectCladeAnchors.resolve(List.of(
                entry("lepidoptera", "Lepidoptera")));
        assertThat(anchor.clade()).isEqualTo(CladeName.of("lepidoptera"));
        assertThat(anchor.gapLabel()).isNull();
    }

    @Test
    void unplacedOrderFallsToInsectaWithGap() {
        Anchor anchor = InsectCladeAnchors.resolve(List.of(
                entry(null, "Odonata")));
        assertThat(anchor.clade()).isEqualTo(INSECTA);
        assertThat(anchor.gapLabel()).isEqualTo("Odonata");
    }

    @Test
    void currentEntityPlacementWinsWithNoGap() {
        // genus battus is placed in tribe Troidini, deeper than its family's Papilionidae
        Anchor anchor = InsectCladeAnchors.resolve(List.of(
                entry("troidini", "Battus"),
                entry("papilionidae", "Papilionidae"),
                entry("lepidoptera", "Lepidoptera")));
        assertThat(anchor.clade()).isEqualTo(CladeName.of("troidini"));
        assertThat(anchor.gapLabel()).isNull();
    }

    @Test
    void deepGapAnchorsAtNearestPlacedAncestor() {
        // species unplaced; genus vanessa is placed in the Papilionoidea superfamily,
        // so the trail descends there and gaps at the species
        Anchor anchor = InsectCladeAnchors.resolve(List.of(
                entry(null, "Vanessa cardui"),
                entry("papilionoidea", "Vanessa"),
                entry("lepidoptera", "Nymphalidae"),
                entry("lepidoptera", "Lepidoptera")));
        assertThat(anchor.clade()).isEqualTo(CladeName.of("papilionoidea"));
        assertThat(anchor.gapLabel()).isEqualTo("Vanessa cardui");
    }

    @Test
    void fullyUnplacedLineageFallsToInsectaWithCurrentEntityGap() {
        Anchor anchor = InsectCladeAnchors.resolve(List.of(
                entry(null, "Libellula saturata"),
                entry(null, "Libellula"),
                entry(null, "Libellulidae"),
                entry(null, "Odonata")));
        assertThat(anchor.clade()).isEqualTo(INSECTA);
        assertThat(anchor.gapLabel()).isEqualTo("Libellula saturata");
    }

    @Test
    void anEntryWithAPlacementThatIsNoCladeName_isLeftOutOfTheWalk_andCounted() {
        Anchor anchor = InsectCladeAnchors.resolve(List.of(
                entry("Not A Slug", "Apis"),
                entry("anthophila", "Apidae")));
        assertThat(anchor.clade()).isEqualTo(CladeName.of("anthophila"));
        assertThat(nte.counts().violations("InsectCladeAnchors.resolve.placedIn")).hasSize(1);
    }

    @Test
    void aMissingEntry_isLeftOutOfTheWalk_andCounted() {
        Anchor anchor = InsectCladeAnchors.resolve(Arrays.asList(
                null,
                entry("anthophila", "Apidae")));
        assertThat(anchor.clade()).isEqualTo(CladeName.of("anthophila"));
        assertThat(nte.counts().violations("InsectCladeAnchors.resolve.entry")).hasSize(1);
    }

    private static LineageEntry entry(String placedIn, String displayName) {
        return new LineageEntry(placedIn == null ? null : CladeName.of(placedIn), displayName);
    }
}
