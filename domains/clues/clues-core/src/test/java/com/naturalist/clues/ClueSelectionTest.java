package com.naturalist.clues;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.hierarchy.EolLineage;
import com.naturalist.authority.eol.hierarchy.EolTaxonName;
import com.naturalist.authority.eol.traits.EolPartner;
import com.naturalist.authority.eol.traits.EolPartner.Side;
import com.naturalist.authority.eol.traits.EolTermUri;
import com.naturalist.authority.eol.traits.EolTraitEntityCollections.PartnerCollection;
import com.naturalist.authority.eol.traits.EolTraitName;
import com.naturalist.catalog.CataloguedOrganism;
import com.naturalist.catalog.DisplayName;
import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.catalog.OrganismGroup;
import com.naturalist.ddd.NamedValues;
import com.naturalist.insects.InsectSpeciesName;
import com.naturalist.taxonomy.ScientificName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.stream.IntStream;

import static com.naturalist.authority.eol.traits.EolPartner.Side.OBJECT;
import static com.naturalist.authority.eol.traits.EolPartner.Side.SUBJECT;
import static com.naturalist.clues.ClueKind.EATEN_BY;
import static com.naturalist.clues.ClueKind.EATS;
import static com.naturalist.clues.ClueKind.FLOWERS;
import static com.naturalist.clues.ClueKind.VISITORS;
import static com.naturalist.clues.ClueKind.YOUNG_OF;
import static com.naturalist.clues.ClueKind.YOUNG_ON;
import static org.assertj.core.api.Assertions.assertThat;

/** Which three clues an organism gets, over plain partner lists. */
class ClueSelectionTest {

    private static final EolTermUri PREYS_ON = term("RO_0002439");
    private static final EolTermUri EATS_TERM = term("RO_0002470");
    private static final EolTermUri VISITS = term("RO_0002622");
    private static final EolTermUri HAS_HOST = term("RO_0002454");

    private static final EolPageId BEE_PAGE = EolPageId.of("1045608");
    private static final EolPageId ANIMALS = EolPageId.of("1");
    private static final EolPageId PLANTS = EolPageId.of("281");

    private static final CataloguedOrganism BEE = organism("apis-mellifera", NamedValues.value(BEE_PAGE), OrganismGroup.INSECT);
    private static final CataloguedOrganism CLOVER = organism("trifolium-repens", "703436", OrganismGroup.PLANT);

    /** What the catalogue holds, what the web links, and what EOL calls the rest: each test fills in what it needs. */
    private final Map<EolPageId, CataloguedOrganism> catalogued = new HashMap<>();
    private final Set<EntityRef> linked = new HashSet<>();
    private final Map<EolPageId, EolLineage> lineages = new HashMap<>();

    private record Domain(String value) implements DomainId {
    }

    private static EolTermUri term(String id) {
        return EolTermUri.of("http://purl.obolibrary.org/obo/" + id);
    }

    private static CataloguedOrganism organism(String slug, String page, OrganismGroup group) {
        return new CataloguedOrganism(new EntityRef(new Domain("a-domain"), InsectSpeciesName.of(slug)), EolPageId.of(page),
                group, DisplayName.of("The " + slug), ScientificName.of(slug.replace('-', ' ')));
    }

    private static EolPartner partner(Side side, String page, EolTermUri predicate, int records) {
        return partner(side, page, predicate, records, 0);
    }

    private static EolPartner partner(Side side, String page, EolTermUri predicate, int records, int larval) {
        return new EolPartner(side, EolPageId.of(page), predicate, records, trait(page, "1"), larval,
                larval == 0 ? null : trait(page, "2"));
    }

    private static EolTraitName trait(String page, String last) {
        return EolTraitName.fromTraitPk("R20-PK" + page + last);
    }

    private void catalogue(String slug, String page, OrganismGroup group) {
        catalogued.put(EolPageId.of(page), organism(slug, page, group));
    }

    private void animal(String page, String name) {
        lineages.put(EolPageId.of(page), lineage(ANIMALS, page, name));
    }

    private void plant(String page, String name) {
        lineages.put(EolPageId.of(page), lineage(PLANTS, page, name));
    }

    private static EolLineage lineage(EolPageId kingdom, String page, String name) {
        return new EolLineage(List.of(
                new EolLineage.Step(EolTaxonName.of("eol-kingdom"), kingdom, "Kingdom", null, null),
                new EolLineage.Step(EolTaxonName.of("eol-" + page), EolPageId.of(page), name, null, null)));
    }

    private List<ChosenClue> chosen(CataloguedOrganism focus, List<EolPartner> partners) {
        List<ClueCandidate> shortlist = ClueSelection.shortlist(focus, PartnerCollection.of(partners), catalogued, linked);
        return ClueSelection.choose(shortlist, lineages);
    }

    private static List<ClueKind> kinds(List<ChosenClue> chosen) {
        return chosen.stream().map(ChosenClue::kind).toList();
    }

    private static List<String> pages(List<ChosenClue> chosen) {
        return chosen.stream().map(clue -> NamedValues.value(clue.candidate().partner())).toList();
    }

    @Test
    void takesOneOfEachKindBeforeASecond() {
        catalogue("phidippus-audax", "1213655", OrganismGroup.ARACHNID);
        catalogue("sceloporus-occidentalis", "790717", OrganismGroup.REPTILE);
        catalogued.put(CLOVER.page(), CLOVER);

        List<ChosenClue> clues = chosen(BEE, List.of(
                partner(OBJECT, "1213655", PREYS_ON, 12),
                partner(OBJECT, "790717", EATS_TERM, 6),
                partner(SUBJECT, "703436", VISITS, 272)));

        assertThat(kinds(clues)).containsExactly(EATEN_BY, FLOWERS, EATEN_BY);
        assertThat(pages(clues)).containsExactly("1213655", "703436", "790717");
    }

    @Test
    void neverMoreThanThree() {
        List<EolPartner> partners = new ArrayList<>();
        for (int page = 100; page < 110; page++) {
            animal(String.valueOf(page), "Hunter " + page);
            partners.add(partner(OBJECT, String.valueOf(page), PREYS_ON, 1));
        }

        assertThat(chosen(BEE, partners)).hasSize(3);
    }

    @Test
    void aPlantAsksWhoVisitsItAndWhoseYoung() {
        animal("10", "Visitor");
        animal("20", "Parent");

        List<ChosenClue> clues = chosen(CLOVER, List.of(
                partner(OBJECT, "10", VISITS, 3),
                partner(OBJECT, "20", EATS_TERM, 4, 4),
                partner(OBJECT, "10", PREYS_ON, 9)));

        assertThat(kinds(clues)).containsExactly(VISITORS, YOUNG_OF);
    }

    @Test
    void onlyAnInsectIsAskedWhereItsYoungFeed() {
        plant("20", "Host");
        List<EolPartner> partners = List.of(partner(SUBJECT, "20", EATS_TERM, 4, 4));

        assertThat(kinds(chosen(BEE, partners))).containsExactly(YOUNG_ON);
        assertThat(chosen(organism("phidippus-audax", "1213655", OrganismGroup.ARACHNID), partners)).isEmpty();
    }

    @Test
    void cataloguedComeFirst() {
        catalogue("phidippus-audax", "1213655", OrganismGroup.ARACHNID);
        animal("10", "Often Recorded");

        List<ChosenClue> clues = chosen(BEE, List.of(
                partner(OBJECT, "10", PREYS_ON, 21),
                partner(OBJECT, "1213655", PREYS_ON, 1)));

        assertThat(pages(clues)).containsExactly("1213655", "10");
    }

    @Test
    void mostRecordsFirst_preysOnAndEatsAddedUp() {
        animal("10", "Four");
        animal("20", "Three And Two");

        List<ChosenClue> clues = chosen(BEE, List.of(
                partner(OBJECT, "10", PREYS_ON, 4),
                partner(OBJECT, "20", PREYS_ON, 3),
                partner(OBJECT, "20", EATS_TERM, 2)));

        assertThat(pages(clues)).containsExactly("20", "10");
        assertThat(clues.getFirst().candidate().records()).isEqualTo(5);
    }

    @Test
    void equalCounts_lowestPageFirst() {
        animal("9", "Nine");
        animal("10", "Ten");
        animal("100", "Hundred");

        List<ChosenClue> clues = chosen(BEE, List.of(
                partner(OBJECT, "100", PREYS_ON, 1),
                partner(OBJECT, "10", PREYS_ON, 1),
                partner(OBJECT, "9", PREYS_ON, 1)));

        assertThat(pages(clues)).containsExactly("9", "10", "100");
    }

    @Test
    void sameInput_sameClues() {
        List<EolPartner> partners = new ArrayList<>();
        for (int page = 100; page < 140; page++) {
            animal(String.valueOf(page), "Hunter " + page);
            partners.add(partner(OBJECT, String.valueOf(page), PREYS_ON, page % 3 + 1));
            partners.add(partner(OBJECT, String.valueOf(page), EATS_TERM, page % 4 + 1));
            partners.add(partner(SUBJECT, String.valueOf(page + 100), VISITS, page % 2 + 1));
            plant(String.valueOf(page + 100), "Flower " + page);
        }
        List<ChosenClue> expected = chosen(BEE, partners);

        assertThat(expected).hasSize(3);
        for (int seed = 0; seed < 20; seed++) {
            List<EolPartner> shuffled = new ArrayList<>(partners);
            Collections.shuffle(shuffled, new Random(seed));
            assertThat(chosen(BEE, shuffled)).isEqualTo(expected);
        }
    }

    @Test
    void reversedAsOften_isDropped() {
        animal("10", "Contested");
        List<EolPartner> asOften = List.of(
                partner(OBJECT, "10", PREYS_ON, 2),
                partner(OBJECT, "10", EATS_TERM, 1),
                partner(SUBJECT, "10", EATS_TERM, 3));
        List<EolPartner> lessOften = List.of(
                partner(OBJECT, "10", PREYS_ON, 2),
                partner(OBJECT, "10", EATS_TERM, 1),
                partner(SUBJECT, "10", EATS_TERM, 2));

        assertThat(chosen(BEE, asOften)).isEmpty();
        assertThat(kinds(chosen(BEE, lessOften))).containsExactly(EATEN_BY);
    }

    @Test
    void reversedMoreOften_isTheOtherClue() {
        animal("10", "Prey");

        assertThat(kinds(chosen(BEE, List.of(
                partner(OBJECT, "10", PREYS_ON, 1),
                partner(SUBJECT, "10", PREYS_ON, 5))))).containsExactly(EATS);
    }

    @Test
    void itself_isDropped() {
        animal(NamedValues.value(BEE_PAGE), "Apis mellifera");
        catalogued.put(BEE.page(), BEE);

        assertThat(chosen(BEE, List.of(
                partner(OBJECT, NamedValues.value(BEE_PAGE), PREYS_ON, 5),
                partner(SUBJECT, NamedValues.value(BEE_PAGE), PREYS_ON, 1)))).isEmpty();
    }

    @Test
    void people_areDropped() {
        animal("327955", "Homo sapiens");

        assertThat(chosen(BEE, List.of(partner(OBJECT, "327955", EATS_TERM, 5)))).isEmpty();
    }

    @Test
    void noName_isDropped() {
        assertThat(chosen(BEE, List.of(partner(OBJECT, "10", PREYS_ON, 5)))).isEmpty();

        lineages.put(EolPageId.of("10"), new EolLineage(List.of()));
        assertThat(chosen(BEE, List.of(partner(OBJECT, "10", PREYS_ON, 5)))).isEmpty();
    }

    @Test
    void alreadyLinked_isDropped() {
        CataloguedOrganism pipevine = organism("aristolochia-californica", "596608", OrganismGroup.PLANT);
        catalogued.put(pipevine.page(), pipevine);
        List<EolPartner> partners = List.of(partner(SUBJECT, "596608", EATS_TERM, 9, 9));

        assertThat(chosen(BEE, partners)).hasSize(1);
        linked.add(pipevine.ref());
        assertThat(chosen(BEE, partners)).isEmpty();
    }

    @Test
    void aPlantThatEats_isDropped() {
        plant("10", "Dionaea muscipula");
        catalogued.put(CLOVER.page(), CLOVER);

        assertThat(chosen(BEE, List.of(
                partner(OBJECT, "10", EATS_TERM, 5),
                partner(OBJECT, "703436", EATS_TERM, 5),
                partner(SUBJECT, "10", PREYS_ON, 6)))).isEmpty();
    }

    @Test
    void anAnimalAsFlower_isDropped() {
        animal("10", "Thomisus onustus");
        catalogue("phidippus-audax", "1213655", OrganismGroup.ARACHNID);

        assertThat(chosen(BEE, List.of(
                partner(SUBJECT, "10", VISITS, 5),
                partner(SUBJECT, "1213655", VISITS, 5),
                partner(SUBJECT, "10", HAS_HOST, 5, 5)))).isEmpty();
    }

    @Test
    void youngOnlyFromLarvalSources() {
        plant("10", "Eaten By Adults");
        plant("20", "Eaten By Larvae");

        List<ChosenClue> clues = chosen(BEE, List.of(
                partner(SUBJECT, "10", EATS_TERM, 40),
                partner(SUBJECT, "20", EATS_TERM, 7, 2)));

        assertThat(pages(clues)).containsExactly("20");
        assertThat(kinds(clues)).containsExactly(YOUNG_ON);
        assertThat(clues.getFirst().candidate().records()).isEqualTo(2);
        assertThat(clues.getFirst().candidate().credited()).isEqualTo(trait("20", "2"));
    }

    @Test
    void youngOrderedByAllRecords() {
        plant("596606", "Aristolochia erecta");
        plant("10", "Calystegia longipes");

        List<ChosenClue> clues = chosen(BEE, List.of(
                partner(SUBJECT, "10", HAS_HOST, 2, 2),
                partner(SUBJECT, "596606", HAS_HOST, 1, 1),
                partner(SUBJECT, "596606", EATS_TERM, 42, 1)));

        assertThat(clues).extracting(ChosenClue::scientificName)
                .containsExactly(ScientificName.of("Aristolochia erecta"), ScientificName.of("Calystegia longipes"));
        assertThat(clues.getFirst().candidate().records()).isEqualTo(2);
    }

    @Test
    void creditsTheFirstRecordOfThePredicatesAddedUp() {
        animal("10", "Hunter");
        EolTraitName early = EolTraitName.fromTraitPk("R20-PK1");
        EolTraitName late = EolTraitName.fromTraitPk("R20-PK2");

        List<ChosenClue> clues = chosen(BEE, List.of(
                new EolPartner(OBJECT, EolPageId.of("10"), PREYS_ON, 5, late, 0, null),
                new EolPartner(OBJECT, EolPageId.of("10"), EATS_TERM, 1, early, 0, null)));

        assertThat(clues.getFirst().candidate().credited()).isEqualTo(early);
    }

    /** The names are read for the first twelve of a kind only, so a thirteenth cannot take the place of a nameless one. */
    @Test
    void keepsTheFirstTwelveOfAKind() {
        List<EolPartner> partners = new ArrayList<>(IntStream.rangeClosed(101, 112)
                .mapToObj(page -> partner(OBJECT, String.valueOf(page), PREYS_ON, 2)).toList());
        partners.add(partner(OBJECT, "113", PREYS_ON, 1));
        animal("113", "Thirteenth");

        List<ClueCandidate> shortlist = ClueSelection.shortlist(BEE, PartnerCollection.of(partners), catalogued, linked);

        assertThat(shortlist).hasSize(12);
        assertThat(ClueSelection.pagesToName(shortlist)).hasSize(12).doesNotContain(EolPageId.of("113"));
        assertThat(ClueSelection.choose(shortlist, lineages)).isEmpty();
    }

    @Test
    void pagesToName_leavesOutTheCataloguedAndTheDropped() {
        catalogue("phidippus-audax", "1213655", OrganismGroup.ARACHNID);

        List<ClueCandidate> shortlist = ClueSelection.shortlist(BEE, PartnerCollection.of(List.of(
                partner(OBJECT, "1213655", PREYS_ON, 1),
                partner(OBJECT, "327955", PREYS_ON, 1),
                partner(OBJECT, "10", PREYS_ON, 1))), catalogued, linked);

        assertThat(ClueSelection.pagesToName(shortlist)).containsExactly(EolPageId.of("10"));
    }

    @ParameterizedTest
    @EnumSource(value = OrganismGroup.class, names = "PLANT", mode = EnumSource.Mode.EXCLUDE)
    void everyAnimalGroupCanEat(OrganismGroup group) {
        catalogue("some-animal", "10", group);

        assertThat(kinds(chosen(BEE, List.of(partner(OBJECT, "10", EATS_TERM, 1))))).containsExactly(EATEN_BY);
    }
}
