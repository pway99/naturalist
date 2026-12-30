package com.naturalist.console.eol;

import java.util.Set;
import com.naturalist.taxonomy.TaxonomicGenus;
import com.naturalist.taxonomy.TaxonomicFamily;
import com.naturalist.vertebrates.VertebrateGenusName;
import com.naturalist.vertebrates.VertebrateGenus;
import com.naturalist.vertebrates.VertebrateFamilyName;
import com.naturalist.vertebrates.VertebrateFamily;
import com.naturalist.vertebrates.VertebrateOrderName;
import com.naturalist.vertebrates.VertebrateOrder;
import com.naturalist.vertebrates.VertebrateQuery;
import com.naturalist.vertebrates.VertebrateCommand;
import com.naturalist.arachnids.ArachnidCommand;
import com.naturalist.arachnids.ArachnidQuery;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.hierarchy.EolHierarchyQuery;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.insects.InsectCommand;
import com.naturalist.insects.InsectFamilyInfo;
import com.naturalist.insects.InsectFamilyName;
import com.naturalist.insects.InsectGenusName;
import com.naturalist.insects.InsectOrderInfo;
import com.naturalist.insects.InsectOrderName;
import com.naturalist.insects.InsectQuery;
import com.naturalist.plants.PlantCommand;
import com.naturalist.plants.PlantOrder;
import com.naturalist.plants.PlantOrderName;
import com.naturalist.plants.PlantQuery;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The backfill places every catalogued rank without an EOL page on EOL's test hierarchy and writes the page it lands
 * on; a rank EOL does not place stays without one, counted at INFO, and a page another rank already holds is counted
 * at WARN and left off. The armed gate fails a test whose backfill repeats a select.
 */
class EolPageBackfillTest {

    /** Hymenoptera and Apidae are on EOL's test hierarchy (pages 648 and 677). */
    private static final InsectOrderName HYMENOPTERA = InsectOrderName.of("hymenoptera");

    private static final InsectFamilyName APIDAE = InsectFamilyName.of("apidae");

    /** Bagrada is catalogued without a page; EOL's test hierarchy does not hold it. */
    private static final InsectGenusName BAGRADA = InsectGenusName.of("bagrada");

    /** Lamiales is on EOL's test hierarchy (page 4300). */
    private static final PlantOrderName LAMIALES = PlantOrderName.of("lamiales");

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    private EolPageBackfill backfill() {
        return new EolPageBackfill(nte.get(EolHierarchyQuery.class), List.of(
                new InsectRankPages(nte.get(InsectQuery.class), nte.get(InsectCommand.class)),
                new PlantRankPages(nte.get(PlantQuery.class), nte.get(PlantCommand.class)),
                new ArachnidRankPages(nte.get(ArachnidQuery.class), nte.get(ArachnidCommand.class)),
                new VertebrateRankPages(nte.get(VertebrateQuery.class), nte.get(VertebrateCommand.class))));
    }

    private void clearPages() {
        InsectOrderInfo order = nte.get(InsectQuery.class).orders().getByName(HYMENOPTERA).orElseThrow();
        nte.get(InsectCommand.class).orders().update(order.withEolPage(null));
        InsectFamilyInfo family = nte.get(InsectQuery.class).families().getByName(APIDAE).orElseThrow();
        nte.get(InsectCommand.class).families().update(family.withEolPage(null));
        PlantOrder plantOrder = nte.get(PlantQuery.class).orders().getByName(LAMIALES).orElseThrow();
        nte.get(PlantCommand.class).orders().update(plantOrder.withEolPage(null));
    }

    @Test
    void backfill_ranksWithoutPages_takeThePagesEolPlacesThemOn() {
        clearPages();

        EolPageBackfill.Report report = backfill().backfill();

        assertThat(nte.get(InsectQuery.class).orders().getByName(HYMENOPTERA).orElseThrow().eolPage())
                .isEqualTo(EolPageId.of("648"));
        assertThat(nte.get(InsectQuery.class).families().getByName(APIDAE).orElseThrow().eolPage())
                .isEqualTo(EolPageId.of("677"));
        assertThat(nte.get(PlantQuery.class).orders().getByName(LAMIALES).orElseThrow().eolPage())
                .isEqualTo(EolPageId.of("4300"));
        assertThat(report.written()).isEqualTo(3);
    }

    /** The bird is the gannet: EOL's test hierarchy also holds the mulberry, a plant genus of the same name. */
    @Test
    void backfill_aReptileAndABird_takeTheirPages() {
        VertebrateCommand vertebrates = nte.get(VertebrateCommand.class);
        VertebrateOrder squamata = nte.get(VertebrateQuery.class).orders()
                .getByName(VertebrateOrderName.of("squamata")).orElseThrow();
        vertebrates.orders().update(squamata.withEolPage(null));
        VertebrateFamily corvidae = nte.get(VertebrateQuery.class).families()
                .getByName(VertebrateFamilyName.of("corvidae")).orElseThrow();
        VertebrateGenusName gannets = VertebrateGenusName.of("morus");
        VertebrateFamilyName sulidae = VertebrateFamilyName.of("sulidae");
        vertebrates.families().insert(new VertebrateFamily(sulidae, corvidae.orderName(), TaxonomicFamily.of("Sulidae"),
                corvidae.description(), Set.of(), null, null));
        vertebrates.genera().insert(new VertebrateGenus(gannets, sulidae, TaxonomicFamily.of("Sulidae"),
                TaxonomicGenus.of("Morus"), corvidae.description(), Set.of(), null));

        backfill().backfill();

        assertThat(nte.get(VertebrateQuery.class).orders().getByName(squamata.name()).orElseThrow().eolPage())
                .isEqualTo(EolPageId.of("1704"));
        assertThat(nte.get(VertebrateQuery.class).genera().getByName(gannets).orElseThrow().eolPage())
                .isEqualTo(EolPageId.of("45509064"));
    }

    @Test
    void backfill_aRankEolDoesNotPlace_staysWithoutAPage_countedAtInfo() {
        EolPageBackfill.Report report = backfill().backfill();

        assertThat(nte.get(InsectQuery.class).genera().getByName(BAGRADA).orElseThrow().eolPage()).isNull();
        assertThat(report.written()).as("every other rank already holds its page").isZero();
        assertThat(report.unplaced())
                .as("five ranks EOL's test hierarchy does not hold, and the nine bird orders, which EOL gives no page")
                .isEqualTo(14);
        assertThat(nte.counts().violations("EolPageBackfill.backfillRound.rankPlaced")).hasSize(14);
    }

    @Test
    void backfill_aPageAnotherRankHolds_isCountedAtWarnAndLeftOff() {
        clearPages();
        // our own broken data: another order already holds Hymenoptera's page
        InsectOrderInfo diptera = nte.get(InsectQuery.class).orders().getByName(InsectOrderName.of("diptera"))
                .orElseThrow();
        nte.get(InsectCommand.class).orders().update(diptera.withEolPage(EolPageId.of("648")));

        EolPageBackfill.Report report = backfill().backfill();

        assertThat(nte.get(InsectQuery.class).orders().getByName(HYMENOPTERA).orElseThrow().eolPage()).isNull();
        assertThat(nte.get(InsectQuery.class).families().getByName(APIDAE).orElseThrow().eolPage())
                .as("the rest of the backfill goes on").isEqualTo(EolPageId.of("677"));
        assertThat(report.held()).isEqualTo(1);
        assertThat(nte.counts().violations("EolPageBackfill.backfillRound.pageHeldByAnotherRank")).hasSize(1);
    }

    @Test
    void backfill_twice_writesNothingTheSecondTime() {
        clearPages();
        backfill().backfill();

        EolPageBackfill.Report second = backfill().backfill();

        assertThat(second.written()).isZero();
    }
}
