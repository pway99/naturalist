package com.naturalist.identification;

import com.naturalist.arachnids.ArachnidOrderName;
import com.naturalist.catalog.EntityRef;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.insects.InsectSpeciesName;
import com.naturalist.library.CitationAssociation;
import com.naturalist.library.CitationAssociationId;
import com.naturalist.library.CitationAssociationTestEntitySource;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.photos.Photo;
import com.naturalist.photos.PhotoId;
import com.naturalist.photos.PhotoTestEntitySource;
import com.naturalist.plants.PlantSpeciesName;
import com.naturalist.test.context.Fake;
import com.naturalist.test.context.Wired;
import com.naturalist.usage.UsageEventTestEntitySource;
import com.naturalist.vision.VisionServiceMock;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Moving a catalogue photo over the real photo store, EOL slice, library and usage log. The organism domains' two
 * ports are this module's stand-ins: one {@link IdentificationReceiverMock} and one {@link RankPhotoKeeperMock} each.
 */
class RankPhotoCommandImplTest {

    private static final Instant NOW = Instant.parse("2026-12-25T12:00:00Z");
    private static final Instant ADDED_ON = Instant.parse("2026-05-09T23:38:37Z");
    private static final NaturalistName ADDER = NaturalistName.of("patrick-way");
    private static final NaturalistName ANOTHER = NaturalistName.of("delia-durrell");
    private static final RankPhotoMover ADMIN = new RankPhotoMover(true, null);
    private static final RankPhotoMover NATURALIST = new RankPhotoMover(false, ADDER);
    private static final RankPhotoMover STRANGER = new RankPhotoMover(false, ANOTHER);

    /** photos.json: the public catalogue photo no naturalist owns. */
    private static final PhotoId CATALOGUE_PHOTO = photoId("019b2a00-0003-7000-8000-000000000003");
    /** photos.json: Patrick's own public photo. */
    private static final PhotoId OWNED_PHOTO = photoId("019b2a00-0004-7000-8000-000000000004");

    private static final RankPhoto.Sighted OLD_SIGHTED = new RankPhoto.Sighted(ADDER,
            Instant.parse("2026-05-09T20:00:00Z"), "east trellis wall", "pipevine in flower");
    private static final SightedAs AS = new SightedAs(Instant.parse("2026-05-10T17:00:00Z"), "front yard",
            "Rose Marie");
    private static final RankPhoto.Sighted NEW_SIGHTED = new RankPhoto.Sighted(ADDER, AS.observedOn(),
            AS.location(), AS.notes());

    /** Polistes aurifer in the EOL slice, which routes to insects, and one other link. */
    private static final RankPhotoTarget PAGE = new RankPhotoTarget.Page(CorrectionLinks.parse(
            "https://eol.org/pages/985049\nhttps://bugguide.net/node/view/1838146"));

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Fake
    Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);

    @Wired
    VisionServiceMock vision;

    private final IdentificationReceiverMock insects = IdentificationReceiverMock.insects();
    private final RankPhotoKeeperMock insectPhotos = RankPhotoKeeperMock.insects();
    private final RankPhotoKeeperMock arachnidPhotos = RankPhotoKeeperMock.arachnids();
    private final RankPhotoKeeperMock plantPhotos = RankPhotoKeeperMock.plants();

    private final EntityRef pipevine = new EntityRef(plantPhotos.domain(),
            PlantSpeciesName.of("aristolochia-californica"));
    private final EntityRef sunflower = new EntityRef(plantPhotos.domain(), PlantSpeciesName.of("helianthus-annuus"));
    private final EntityRef swallowtail = new EntityRef(insectPhotos.domain(), InsectSpeciesName.of("battus-philenor"));

    /** The photos the command asked about, by {@link #ask}. */
    private final List<RankPhoto> asked = new ArrayList<>();

    private long usageEvents;

    /** The citations the library is seeded with; {@link #cited()} answers only what a test adds. */
    private Set<CitationAssociationId> seededCitations;

    @BeforeEach
    void handOver() {
        seededCitations = nte.getNamed(CitationAssociationTestEntitySource.class).entityStream()
                .map(CitationAssociation::id)
                .collect(Collectors.toSet());
        IdentificationTestContextInternal context = nte.context(IdentificationTestContextInternal.class);
        context.receivers(List.of(insects, IdentificationReceiverMock.arachnids(),
                IdentificationReceiverMock.plants()));
        context.keepers(List.of(insectPhotos, arachnidPhotos, plantPhotos));
        insects.whenCommitted(() -> insectPhotos.catalogue(insects.ref()));
        plantPhotos.catalogue(pipevine).catalogue(sunflower);
        insectPhotos.catalogue(swallowtail);
        usageEvents = usageEvents();
    }

    // ----- moves -----

    @Test
    void theSeededPhotos_areACataloguePhotoAndAnOwnedOne() {
        PhotoTestEntitySource photos = nte.getNamed(PhotoTestEntitySource.class);

        assertThat(photos.getByName(CATALOGUE_PHOTO)).get().extracting(Photo::owner).isNull();
        assertThat(photos.getByName(OWNED_PHOTO)).get().extracting(Photo::owner).isEqualTo(ADDER);
    }

    @Test
    void admin_movesToACataloguedOrganism() {
        plantPhotos.place(sighted(pipevine, CATALOGUE_PHOTO));

        EntityRef moved = reidentify(ADMIN, CATALOGUE_PHOTO, organism(sunflower), AS);

        assertThat(moved).isEqualTo(sunflower);
        assertThat(plantPhotos.photosOn(pipevine)).isEmpty();
        assertThat(plantPhotos.photosOn(sunflower))
                .containsExactly(new RankPhoto(sunflower, CATALOGUE_PHOTO, ADDED_ON, NEW_SIGHTED));
    }

    @Test
    void admin_movesAcrossDomains() {
        plantPhotos.place(sighted(pipevine, CATALOGUE_PHOTO));

        EntityRef moved = reidentify(ADMIN, CATALOGUE_PHOTO, organism(swallowtail), AS);

        assertThat(moved).isEqualTo(swallowtail);
        assertThat(plantPhotos.photosOn(pipevine)).isEmpty();
        assertThat(insectPhotos.photosOn(swallowtail))
                .containsExactly(new RankPhoto(swallowtail, CATALOGUE_PHOTO, ADDED_ON, NEW_SIGHTED));
    }

    @Test
    void admin_movesAPhotoWithoutObservation_whichStaysWithoutOne() {
        plantPhotos.place(unsighted(pipevine, CATALOGUE_PHOTO));

        reidentify(ADMIN, CATALOGUE_PHOTO, organism(sunflower), null);

        assertThat(plantPhotos.photosOn(pipevine)).isEmpty();
        assertThat(plantPhotos.photosOn(sunflower)).containsExactly(unsighted(sunflower, CATALOGUE_PHOTO));
    }

    @Test
    void naturalistWhoAddedIt_movesIt() {
        plantPhotos.place(sighted(pipevine, CATALOGUE_PHOTO));

        assertThat(reidentify(NATURALIST, CATALOGUE_PHOTO, organism(sunflower), AS)).isEqualTo(sunflower);

        assertThat(plantPhotos.photosOn(pipevine)).isEmpty();
        assertThat(plantPhotos.photosOn(sunflower)).hasSize(1);
    }

    @Test
    void missingRank_isCreated_withoutVisionOrBudget_forAnAdmin() {
        assertMissingRankCreated(ADMIN, null);
    }

    @Test
    void missingRank_isCreated_withoutVisionOrBudget_forTheNaturalist() {
        assertMissingRankCreated(NATURALIST, ADDER);
    }

    private void assertMissingRankCreated(RankPhotoMover mover, @Nullable NaturalistName namedBy) {
        plantPhotos.place(sighted(pipevine, CATALOGUE_PHOTO));

        EntityRef moved = reidentify(mover, CATALOGUE_PHOTO, PAGE, AS);

        assertThat(moved).isEqualTo(insects.ref());
        assertThat(insects.committed()).hasSize(1);
        assertThat(insects.pages()).singleElement().extracting(PagePlacement::naturalist).isEqualTo(namedBy);
        assertThat(plantPhotos.photosOn(pipevine)).isEmpty();
        assertThat(insectPhotos.photosOn(insects.ref())).singleElement()
                .extracting(RankPhoto::sighted).isEqualTo(NEW_SIGHTED);
        assertThat(cited()).as("the page and the other link").hasSize(2);
        assertThat(vision.receivedCalls()).isEmpty();
        assertThat(usageEvents()).as("charged to nobody").isEqualTo(usageEvents);
    }

    @Test
    void heldPage_isCitedAndNotCreatedAgain() {
        holdThePage();
        plantPhotos.place(sighted(pipevine, CATALOGUE_PHOTO));

        assertThat(reidentify(ADMIN, CATALOGUE_PHOTO, PAGE, AS)).isEqualTo(insects.ref());

        assertThat(insects.pages()).isEmpty();
        assertThat(insects.committed()).isEmpty();
        assertThat(insectPhotos.photosOn(insects.ref())).hasSize(1);
        assertThat(cited()).hasSize(2);
    }

    // ----- not found -----

    @Test
    void anotherNaturalist_isNotFound() {
        plantPhotos.place(sighted(pipevine, CATALOGUE_PHOTO));

        assertNotFound(STRANGER, CATALOGUE_PHOTO, organism(sunflower), "mayMove");
        assertThat(plantPhotos.photosOn(pipevine)).hasSize(1);
    }

    @Test
    void anotherNaturalist_uncataloguedPage_createsNoRankAndCitesNothing() {
        plantPhotos.place(sighted(pipevine, CATALOGUE_PHOTO));

        assertNotFound(STRANGER, CATALOGUE_PHOTO, PAGE, "mayMove");
    }

    @Test
    void anotherNaturalist_photoAlreadyMoved_isNotFound_andTheOldRankIsNotCleared() {
        plantPhotos.place(sighted(sunflower, CATALOGUE_PHOTO));

        assertNotFound(STRANGER, CATALOGUE_PHOTO, organism(sunflower), "mayMove");
    }

    @Test
    void naturalist_photoWithoutObservation_isNotFound() {
        plantPhotos.place(unsighted(pipevine, CATALOGUE_PHOTO));

        assertNotFound(NATURALIST, CATALOGUE_PHOTO, organism(sunflower), "mayMove");
    }

    @Test
    void ownedPhoto_isNotFound_evenForAnAdmin() {
        plantPhotos.place(sighted(pipevine, OWNED_PHOTO));

        assertNotFound(ADMIN, OWNED_PHOTO, organism(sunflower), "cataloguePhoto");
        assertCounted("mayMove");
    }

    @Test
    void photoMissingFromTheStore_isNotFound() {
        PhotoId unstored = PhotoId.create();
        plantPhotos.place(sighted(pipevine, unstored));

        assertNotFound(ADMIN, unstored, organism(sunflower), "photoStored");
    }

    @Test
    void refusedMove_createsNoRankAndCitesNothing() {
        assertNotFound(ADMIN, CATALOGUE_PHOTO, PAGE, "photoOnEitherRank");
    }

    @Test
    void fromADomainWithoutAKeeper_isNotFound() {
        EntityRef elsewhere = new EntityRef(() -> "minerals", pipevine.name());

        assertThat(refusal(() -> command().reidentify(ADMIN, elsewhere, CATALOGUE_PHOTO, organism(sunflower),
                found -> AS)))
                .isEqualTo(RankPhotoRefused.Reason.NOT_FOUND);
        assertCounted("fromDomainKept");
    }

    // ----- the target -----

    @Test
    void sameRank_isRefused_andCitesNothing() {
        plantPhotos.place(sighted(pipevine, CATALOGUE_PHOTO));
        holdThePage();
        insectPhotos.place(sighted(insects.ref(), CATALOGUE_PHOTO));

        assertThat(refusal(() -> reidentify(ADMIN, CATALOGUE_PHOTO, organism(pipevine), AS)))
                .isEqualTo(RankPhotoRefused.Reason.SAME_RANK);
        assertThat(refusal(() -> command().reidentify(ADMIN, insects.ref(), CATALOGUE_PHOTO, PAGE, found -> AS)))
                .isEqualTo(RankPhotoRefused.Reason.SAME_RANK);

        assertThat(cited()).isEmpty();
        assertNothingKeptOrRemoved();
    }

    /** The receiver did not know the page's rank, yet it landed on the old one: a remove would lose the photo. */
    @Test
    void createdRankIsTheOldOne_isRefused_andThePhotoStays() {
        insectPhotos.place(sighted(insects.ref(), CATALOGUE_PHOTO));

        assertThat(refusal(() -> command().reidentify(ADMIN, insects.ref(), CATALOGUE_PHOTO, PAGE, found -> AS)))
                .isEqualTo(RankPhotoRefused.Reason.SAME_RANK);

        assertThat(insectPhotos.photosOn(insects.ref())).hasSize(1);
        assertNothingKeptOrRemoved();
        assertCounted("landedOnAnotherRank");
    }

    @Test
    void organismNotCatalogued_isRefused() {
        plantPhotos.place(sighted(pipevine, CATALOGUE_PHOTO));
        EntityRef unknown = new EntityRef(arachnidPhotos.domain(), ArachnidOrderName.of("araneae"));
        EntityRef elsewhere = new EntityRef(() -> "minerals", sunflower.name());

        assertThat(refusal(() -> reidentify(ADMIN, CATALOGUE_PHOTO, organism(unknown), AS)))
                .isEqualTo(RankPhotoRefused.Reason.NOT_CATALOGUED);
        assertThat(refusal(() -> reidentify(ADMIN, CATALOGUE_PHOTO, organism(elsewhere), AS)))
                .as("a domain without a keeper")
                .isEqualTo(RankPhotoRefused.Reason.NOT_CATALOGUED);

        assertNothingKeptOrRemoved();
        assertCounted("targetCatalogued");
        assertCounted("targetDomainKept");
    }

    @Test
    void unknownPage_isRefusedAsThePageCataloguerRefusesIt() {
        plantPhotos.place(sighted(pipevine, CATALOGUE_PHOTO));

        assertThatThrownBy(() -> reidentify(ADMIN, CATALOGUE_PHOTO,
                new RankPhotoTarget.Page(CorrectionLinks.parse("999999999")), AS))
                .isInstanceOfSatisfying(IdentificationRefused.class, refused -> assertThat(refused.reason())
                        .isEqualTo(IdentificationRefused.Reason.UNKNOWN_PAGE));

        assertNothingKeptOrRemoved();
    }

    /** A wiring defect: the page's domain has a receiver and no keeper, so no rank is created. */
    @Test
    void pageOfADomainWithoutAKeeper_isRefusedBeforeARankIsCreated() {
        nte.context(IdentificationTestContextInternal.class).keepers(List.of(plantPhotos));
        plantPhotos.place(sighted(pipevine, CATALOGUE_PHOTO));

        assertThatThrownBy(() -> reidentify(ADMIN, CATALOGUE_PHOTO, PAGE, AS))
                .isInstanceOf(InvariantViolationException.class);

        assertCounted("receiverHasKeeper");
        assertNoRankCreatedAndNothingCited();
        assertNothingKeptOrRemoved();
    }

    // ----- finishing a move -----

    @Test
    void keepFails_photoStaysOnTheOldRank_andIsNeverRemoved() {
        IllegalStateException failure = new IllegalStateException("the target's store is down");
        plantPhotos.place(sighted(pipevine, CATALOGUE_PHOTO));
        insectPhotos.failNextKeep(failure);

        assertThatThrownBy(() -> reidentify(ADMIN, CATALOGUE_PHOTO, organism(swallowtail), AS)).isSameAs(failure);

        assertThat(plantPhotos.photosOn(pipevine)).containsExactly(sighted(pipevine, CATALOGUE_PHOTO));
        assertThat(plantPhotos.removed()).isEmpty();
        assertThat(insectPhotos.photosOn(swallowtail)).isEmpty();
    }

    @Test
    void removeFails_photoIsOnBoth_andTheSameMoveFinishesIt() {
        IllegalStateException failure = new IllegalStateException("the old rank's store is down");
        plantPhotos.place(sighted(pipevine, CATALOGUE_PHOTO)).failNextRemove(failure);

        assertThatThrownBy(() -> reidentify(ADMIN, CATALOGUE_PHOTO, PAGE, AS)).isSameAs(failure);
        assertThat(plantPhotos.photosOn(pipevine)).hasSize(1);
        assertThat(insectPhotos.photosOn(insects.ref())).hasSize(1);
        List<CitationAssociation> firstCited = cited();
        assertThat(firstCited).as("the page and the other link").hasSize(2);

        assertThat(reidentify(ADMIN, CATALOGUE_PHOTO, PAGE, AS)).isEqualTo(insects.ref());
        assertThat(cited()).as("cited again, and kept once").containsExactlyInAnyOrderElementsOf(firstCited);
        assertThat(plantPhotos.photosOn(pipevine)).isEmpty();
        assertThat(insectPhotos.photosOn(insects.ref())).hasSize(1);
        assertThat(insects.committed()).as("the rank is created once").hasSize(1);
    }

    @Test
    void alreadyMoved_isDone_andStillClearsTheOldRankOfARowNobodyCanRead() {
        holdThePage();
        insectPhotos.place(sighted(insects.ref(), CATALOGUE_PHOTO));
        plantPhotos.placeUnreadable(sighted(pipevine, CATALOGUE_PHOTO));

        assertThat(reidentify(ADMIN, CATALOGUE_PHOTO, PAGE, AS)).isEqualTo(insects.ref());

        assertThat(insectPhotos.kept()).isEmpty();
        assertThat(plantPhotos.photosOn(pipevine)).isEmpty();
        assertThat(insectPhotos.photosOn(insects.ref()))
                .containsExactly(sighted(insects.ref(), CATALOGUE_PHOTO));
        assertThat(cited()).as("not cited again").isEmpty();
    }

    @Test
    void unreadablePhoto_isNotFound_andStays() {
        plantPhotos.placeUnreadable(sighted(pipevine, CATALOGUE_PHOTO));

        assertNotFound(ADMIN, CATALOGUE_PHOTO, organism(sunflower), "photoOnEitherRank");
        assertThat(plantPhotos.photosOn(pipevine)).hasSize(1);
    }

    // ----- what is said about the sighting -----

    @Test
    void photoWithSighted_needsSightedAs() {
        plantPhotos.place(sighted(pipevine, CATALOGUE_PHOTO));

        assertThat(refusal(() -> reidentify(ADMIN, CATALOGUE_PHOTO, PAGE, null)))
                .isEqualTo(RankPhotoRefused.Reason.DAY_MISSING);

        assertCounted("dayGiven");
        assertNoRankCreatedAndNothingCited();
        assertNothingKeptOrRemoved();
    }

    @Test
    void photoWithoutSighted_takesNoSightedAs() {
        plantPhotos.place(unsighted(pipevine, CATALOGUE_PHOTO));

        assertThatThrownBy(() -> reidentify(ADMIN, CATALOGUE_PHOTO, PAGE, AS))
                .isInstanceOf(InvariantViolationException.class);

        assertCounted("sightedAsGiven");
        assertNoRankCreatedAndNothingCited();
        assertNothingKeptOrRemoved();
    }

    @Test
    void seenOnADayToCome_isRefused() {
        plantPhotos.place(sighted(pipevine, CATALOGUE_PHOTO));

        assertThat(refusal(() -> reidentify(ADMIN, CATALOGUE_PHOTO, PAGE,
                new SightedAs(NOW.plusSeconds(1), null, null))))
                .isEqualTo(RankPhotoRefused.Reason.DAY_TO_COME);

        assertCounted("observedByNow");
        assertNoRankCreatedAndNothingCited();
        assertNothingKeptOrRemoved();
    }

    @Test
    void seenAs_isAskedOnce_withThePhotoAsFound_beforeARankIsCreated() {
        plantPhotos.place(sighted(pipevine, CATALOGUE_PHOTO));

        command().reidentify(ADMIN, pipevine, CATALOGUE_PHOTO, PAGE, found -> {
            asked.add(found);
            assertNoRankCreatedAndNothingCited();
            assertNothingKeptOrRemoved();
            return AS;
        });

        assertThat(asked).containsExactly(sighted(pipevine, CATALOGUE_PHOTO));
        assertThat(insects.committed()).hasSize(1);
    }

    @Test
    void seenAs_isNotAsked_whenTheMoverIsRefused() {
        plantPhotos.place(sighted(pipevine, CATALOGUE_PHOTO));

        assertThat(refusal(() -> command().reidentify(STRANGER, pipevine, CATALOGUE_PHOTO, PAGE, this::ask)))
                .isEqualTo(RankPhotoRefused.Reason.NOT_FOUND);

        assertThat(asked).isEmpty();
    }

    @Test
    void seenAs_isNotAsked_whenThePhotoWasAlreadyMoved() {
        plantPhotos.place(sighted(sunflower, CATALOGUE_PHOTO));

        assertThat(command().reidentify(ADMIN, pipevine, CATALOGUE_PHOTO, organism(sunflower), this::ask))
                .isEqualTo(sunflower);

        assertThat(asked).isEmpty();
    }

    @Test
    void seenAs_isRequired() {
        plantPhotos.place(sighted(pipevine, CATALOGUE_PHOTO));

        assertThatThrownBy(() -> command().reidentify(ADMIN, pipevine, CATALOGUE_PHOTO, PAGE, null))
                .isInstanceOf(InvariantViolationException.class);

        assertNoRankCreatedAndNothingCited();
        assertNothingKeptOrRemoved();
    }

    // ----- staging and reading -----

    private SightedAs ask(RankPhoto found) {
        asked.add(found);
        return AS;
    }

    private RankPhotoCommand command() {
        return nte.get(RankPhotoCommand.class);
    }

    /** Moves {@code photo} from the pipevine. */
    private EntityRef reidentify(RankPhotoMover mover, PhotoId photo, RankPhotoTarget to, @Nullable SightedAs as) {
        return command().reidentify(mover, pipevine, photo, to, found -> as);
    }

    /** The page's rank is catalogued before the test. */
    private void holdThePage() {
        insects.hold();
        insectPhotos.catalogue(insects.ref());
    }

    private void assertNotFound(RankPhotoMover mover, PhotoId photo, RankPhotoTarget to, String cause) {
        assertThat(refusal(() -> reidentify(mover, photo, to, AS))).isEqualTo(RankPhotoRefused.Reason.NOT_FOUND);
        assertCounted(cause);
        assertNoRankCreatedAndNothingCited();
        assertNothingKeptOrRemoved();
    }

    private void assertNoRankCreatedAndNothingCited() {
        assertThat(insects.modelCalls()).as("the receiver was never prepared").isZero();
        assertThat(insects.committed()).isEmpty();
        assertThat(cited()).isEmpty();
    }

    private void assertNothingKeptOrRemoved() {
        for (RankPhotoKeeperMock keeper : List.of(insectPhotos, arachnidPhotos, plantPhotos)) {
            assertThat(keeper.kept()).isEmpty();
            assertThat(keeper.removed()).isEmpty();
        }
    }

    private void assertCounted(String check) {
        assertThat(nte.counts().violations("RankPhotoCommandImpl.reidentify." + check)).as(check).hasSize(1);
    }

    /** What the library holds by a correction. */
    private List<CitationAssociation> cited() {
        return nte.getNamed(CitationAssociationTestEntitySource.class).entityStream()
                .filter(association -> !seededCitations.contains(association.id()))
                .filter(association -> PageCataloguer.CORRECTION_NOTE.equals(association.note()))
                .toList();
    }

    private long usageEvents() {
        return nte.getNamed(UsageEventTestEntitySource.class).entityStream().count();
    }

    private static RankPhotoRefused.Reason refusal(Runnable call) {
        try {
            call.run();
        } catch (RankPhotoRefused refused) {
            return refused.reason();
        }
        throw new AssertionError("not refused");
    }

    private static RankPhotoTarget organism(EntityRef ref) {
        return new RankPhotoTarget.Organism(ref);
    }

    private static RankPhoto sighted(EntityRef subject, PhotoId photo) {
        return new RankPhoto(subject, photo, ADDED_ON, OLD_SIGHTED);
    }

    private static RankPhoto unsighted(EntityRef subject, PhotoId photo) {
        return new RankPhoto(subject, photo, ADDED_ON, null);
    }

    private static PhotoId photoId(String value) {
        return PhotoId.of(UUID.fromString(value));
    }
}
