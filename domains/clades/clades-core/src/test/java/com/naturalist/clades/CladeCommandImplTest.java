package com.naturalist.clades;

import com.naturalist.authority.CitationName;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.events.DomainEvents;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.fieldnotes.Description;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The rules {@link CladeCommand} enforces across clades and domains, against the seed, and how it writes a clade's
 * references. EOL page ids are the seed's (EOL Dynamic Hierarchy 3.2).
 */
class CladeCommandImplTest {

    private static final EolPageId ROSIDS = EolPageId.of("47107717");
    private static final EolPageId FABALES = EolPageId.of("4276");
    private static final EolPageId MALPIGHIALES = EolPageId.of("4188");
    private static final EolPageId ROSALES = EolPageId.of("4385");
    private static final EolPageId BRASSICALES = EolPageId.of("4207");
    private static final EolPageId CUCURBITALES = EolPageId.of("6154336");
    private static final CitationName APG_IV = CitationName.of("apg-iv-2016");
    private static final CitationName DROSOPHYLA = CitationName.of("finet-2021-drosophyla");

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    CladeCommand command;

    @Wired
    CladeQuery query;

    @Wired
    DomainEvents events;

    @Test
    void save_publishesCladesChangedForTheSavedClade() {
        List<CladesChanged> heard = new ArrayList<>();
        events.subscribe(CladesChanged.class, heard::add);
        Clade cucurbitales = clade("cucurbitales", CladeInfo.OnEol.of(CUCURBITALES), Set.of());

        command.save(cucurbitales);

        assertThat(heard).containsExactly(CladesChanged.of(cucurbitales.name()));
    }

    @Test
    void save_noClade_isRefusedUnderItsOwnName() {
        assertThatThrownBy(() -> command.save(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("CladeCommandImpl.save.clade");
    }

    @Test
    void save_refused_publishesNothing() {
        List<CladesChanged> heard = new ArrayList<>();
        events.subscribe(CladesChanged.class, heard::add);
        Clade second = clade("rosids-again", CladeInfo.OnEol.of(ROSIDS), Set.of());

        assertThatThrownBy(() -> command.save(second))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("uniqueBookmark");
        assertThat(heard).isEmpty();
    }

    @Test
    void save_secondBookmarkOnOneNode_isRefused() {
        Clade second = clade("rosids-again", CladeInfo.OnEol.of(ROSIDS), Set.of());

        assertThatThrownBy(() -> command.save(second))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("uniqueBookmark");
        assertThat(query.getByName(second.name())).isEmpty();
    }

    @Test
    void save_bookmarkOnAnUpperBoundary_isAccepted() {
        // Cucurbitales has no bookmark yet; Fabids' boundaries do not make it one.
        Clade cucurbitales = clade("cucurbitales", CladeInfo.OnEol.of(CUCURBITALES), Set.of());

        command.save(cucurbitales);

        assertThat(query.getByName(cucurbitales.name())).contains(cucurbitales);
    }

    @Test
    void save_overlappingWithoutNesting_isRefused() {
        // Fabids gathers Fabales, Malpighiales and Rosales under Rosids; this one takes Fabales and a malvid order.
        Clade overlapping = clade("fabids-and-more",
                CladeInfo.BetweenRungs.of(ROSIDS, Set.of(FABALES, BRASSICALES)), Set.of(APG_IV));

        assertThatThrownBy(() -> command.save(overlapping))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("nestedOrDisjoint");
    }

    @Test
    void save_nestedInsideAnother_isAccepted() {
        Clade nested = clade("fabids-core",
                CladeInfo.BetweenRungs.of(ROSIDS, Set.of(FABALES, ROSALES)), Set.of(APG_IV));

        command.save(nested);

        assertThat(query.getByName(nested.name())).contains(nested);
    }

    @Test
    void save_holdingAnotherWhole_isAccepted() {
        Clade wider = clade("fabids-and-cucurbitales",
                CladeInfo.BetweenRungs.of(ROSIDS, Set.of(FABALES, MALPIGHIALES, ROSALES, CUCURBITALES)),
                Set.of(APG_IV));

        command.save(wider);

        assertThat(query.getByName(wider.name())).contains(wider);
    }

    @Test
    void save_samePlacementAsAnother_isRefused() {
        // Fabids' exact boundaries under another name: two clades a trail could not tell apart.
        Clade twin = clade("fabids-twin",
                CladeInfo.BetweenRungs.of(ROSIDS, Set.of(FABALES, MALPIGHIALES, ROSALES)), Set.of(APG_IV));

        assertThatThrownBy(() -> command.save(twin))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("distinctPlacement");
        assertThat(query.getByName(twin.name())).isEmpty();
    }

    @Test
    void save_betweenRungsUnderABookmarkedNode_isAccepted() {
        // Rosids is bookmarked; a new between-rungs clade under it, apart from Fabids and Malvids, is fine.
        Clade underRosids = clade("cucurbit-group",
                CladeInfo.BetweenRungs.of(ROSIDS, Set.of(CUCURBITALES)), Set.of(APG_IV));

        command.save(underRosids);

        assertThat(query.getByName(underRosids.name())).contains(underRosids);
    }

    @Test
    void save_unknownCitation_isRefused() {
        Clade unreferenced = clade("cucurbitales",
                CladeInfo.OnEol.of(CUCURBITALES), Set.of(CitationName.of("unobtainium-2099")));

        assertThatThrownBy(() -> command.save(unreferenced))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("referencesKnown");
        assertThat(query.getByName(unreferenced.name())).isEmpty();
    }

    @Test
    void save_betweenRungsWithoutAReference_isRefusedAndWritesNothing() {
        Clade unrecognised = clade("cucurbit-group", CladeInfo.BetweenRungs.of(ROSIDS, Set.of(CUCURBITALES)), Set.of());

        assertThatThrownBy(() -> command.save(unrecognised))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("betweenRungsHasReference");
        assertThat(query.getByName(unrecognised.name())).isEmpty();
    }

    @Test
    void save_cladeOverItself_isAccepted() {
        Clade fabids = query.getByName(TestCladesIdentifiers.Clades.Fabids.name).orElseThrow();
        Clade redescribed = fabids.withInfo(fabids.info().withDescription(description()));

        command.save(redescribed);

        assertThat(query.getByName(fabids.name())).contains(redescribed);
    }

    @Test
    void save_replacingACitation_deletesTheOldReferenceAndKeepsTheOthers() {
        Clade fabids = query.getByName(TestCladesIdentifiers.Clades.Fabids.name).orElseThrow();
        Clade recited = Clade.citing(fabids.info(), Set.of(APG_IV, DROSOPHYLA));

        command.save(recited);
        Clade stored = query.getByName(fabids.name()).orElseThrow();

        assertThat(stored.citations()).containsExactlyInAnyOrder(APG_IV, DROSOPHYLA);
        assertThat(stored.references()).extracting(CladeReference::id)
                .contains(TestCladesIdentifiers.Clades.Fabids.References.ApgIv);

        command.save(Clade.citing(fabids.info(), Set.of(DROSOPHYLA)));

        assertThat(query.getByName(fabids.name()).orElseThrow().citations()).containsExactly(DROSOPHYLA);
        assertThat(query.references().getByName(TestCladesIdentifiers.Clades.Fabids.References.ApgIv)).isEmpty();
    }

    @Test
    void save_movingABookmarkOntoAnother_isRefused() {
        Clade anthophila = query.getByName(TestCladesIdentifiers.Clades.Anthophila.name).orElseThrow();
        Clade moved = anthophila.withInfo(anthophila.info().withPlacement(CladeInfo.OnEol.of(ROSIDS)));

        assertThatThrownBy(() -> command.save(moved))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("uniqueBookmark");
    }

    /** Every rule is checked before the refusal, so the user sees each one their clade breaks, not only the first. */
    @Test
    void save_breakingTwoRules_namesBothInTheRefusal() {
        Clade twinCitingNothingKnown = clade("fabids-twin",
                CladeInfo.BetweenRungs.of(ROSIDS, Set.of(FABALES, MALPIGHIALES, ROSALES)),
                Set.of(CitationName.of("unobtainium-2099")));

        assertThatThrownBy(() -> command.save(twinCitingNothingKnown))
                .isInstanceOfSatisfying(InvariantViolationException.class, refusal -> assertThat(refusal.violations())
                        .extracting(violation -> violation.name().substring(violation.name().lastIndexOf('.') + 1))
                        .containsExactlyInAnyOrder("distinctPlacement", "referencesKnown"));
        assertThat(query.getByName(twinCitingNothingKnown.name())).isEmpty();
    }

    private static Clade clade(String name, CladeInfo.Placement placement, Set<CitationName> citations) {
        return Clade.citing(CladeInfo.of(CladeName.of(name), "Clade " + name, description(), placement), citations);
    }

    private static Description description() {
        return new Description("A preschool line.", "An elementary line.", "A secondary line.", "A university line.");
    }
}
