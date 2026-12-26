package com.naturalist.zone;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ecology.TestEcologyIdentifiers;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.ImageStore;
import com.naturalist.observation.ImageStoreMock;
import com.naturalist.observation.ImageUpload;
import com.naturalist.photos.Photo;
import com.naturalist.photos.PhotoCommand;
import com.naturalist.photos.PhotoId;
import com.naturalist.photos.PhotoQuery;
import com.naturalist.photos.Visibility;
import com.naturalist.test.context.Fake;
import com.naturalist.test.context.Wired;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

class ZoneCommandImplTest {

    private static final NaturalistName PATRICK = TestEcologyIdentifiers.Naturalists.Patrick.name;
    private static final NaturalistName DELIA = TestEcologyIdentifiers.Naturalists.Delia.name;

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Fake
    ImageStore imageStore = new ImageStoreMock();

    @Wired
    ZoneCommand command;

    @Wired
    ZoneQuery query;

    @Wired
    ZoneRepository.InfoRepository infoRepository;

    @Wired
    ZoneRepository.PhotoRepository photoRepository;

    @Wired
    PhotoQuery photoQuery;

    @Wired
    PhotoCommand photoStore;

    private ZoneInfo stored(ZoneId id) {
        return query.info().findByNameSet(Set.of(id)).stream().findFirst().orElseThrow();
    }

    @Test
    void add_startsPrivate_ownedByCaller_andIsVisibleOnlyToThem() {
        ZoneId id = command.add(PATRICK, ZoneName.of("Greenhouse"), ZoneType.CONTAINER);

        ZoneInfo added = stored(id);
        assertThat(added.sharing()).isEqualTo(ZoneSharing.PRIVATE);
        assertThat(added.owner()).isEqualTo(PATRICK);
        assertThat(added.name()).isEqualTo(ZoneName.of("Greenhouse"));
        assertThat(query.info().visibleTo(PATRICK).stream()).extracting(ZoneInfo::id).contains(id);
        assertThat(query.info().visibleTo(DELIA).stream()).extracting(ZoneInfo::id).doesNotContain(id);
    }

    @Test
    void add_nameTheOwnerUses_isRefused() {
        assertThatThrownBy(() -> command.add(PATRICK, ZoneName.of("Backyard"), ZoneType.BORDER))
                .isInstanceOf(ZoneNameTakenException.class);
    }

    @Test
    void add_nameTheOwnerUsesInAnotherCase_isRefused() {
        assertThatThrownBy(() -> command.add(PATRICK, ZoneName.of("backyard"), ZoneType.BORDER))
                .isInstanceOf(ZoneNameTakenException.class);
    }

    @Test
    void add_nameAnotherOwnerUses_isAccepted() {
        ZoneId id = command.add(DELIA, ZoneName.of("Backyard"), ZoneType.BORDER);

        assertThat(stored(id).owner()).isEqualTo(DELIA);
    }

    @Test
    void rename_byOwner_changesNameKeepsId() {
        command.rename(PATRICK, TestZoneIdentifiers.Zone.Box1.id, ZoneName.of("Box One"));

        ZoneInfo renamed = stored(TestZoneIdentifiers.Zone.Box1.id);
        assertThat(renamed.name()).isEqualTo(ZoneName.of("Box One"));
        assertThat(renamed.id()).isEqualTo(TestZoneIdentifiers.Zone.Box1.id);
    }

    @Test
    void rename_toOwnName_isRefused() {
        assertThatThrownBy(() -> command.rename(PATRICK, TestZoneIdentifiers.Zone.Box1.id, ZoneName.of("Backyard")))
                .isInstanceOf(ZoneNameTakenException.class);
    }

    @Test
    void rename_changingOnlyTheCase_keepsTheNewCase() {
        command.rename(PATRICK, TestZoneIdentifiers.Zone.Box1.id, ZoneName.of("BOX 1"));

        assertThat(stored(TestZoneIdentifiers.Zone.Box1.id).name()).isEqualTo(ZoneName.of("BOX 1"));
    }

    @Test
    void rename_toItsOwnCurrentName_isANoOp() {
        ZoneInfo before = stored(TestZoneIdentifiers.Zone.Box1.id);

        command.rename(PATRICK, TestZoneIdentifiers.Zone.Box1.id, before.name());

        assertThat(stored(TestZoneIdentifiers.Zone.Box1.id)).isEqualTo(before);
    }

    @Test
    void rename_byOtherNaturalist_isRefused() {
        assertThatThrownBy(() -> command.rename(DELIA, TestZoneIdentifiers.Zone.Box1.id, ZoneName.of("Mine")))
                .isInstanceOf(NotZoneOwnerException.class);
    }

    @Test
    void rename_ofMissingZone_isRefusedAsNotOwner() {
        assertThatThrownBy(() -> command.rename(PATRICK, ZoneId.create(), ZoneName.of("Nowhere")))
                .isInstanceOf(NotZoneOwnerException.class);
    }

    @Test
    void missingZone_andStrangersZone_areRefusedWithTheSameMessage() {
        String missing = catchThrowable(() -> command.share(PATRICK, ZoneId.create(), ZoneSharing.EVERYONE))
                .getMessage();
        String strangers = catchThrowable(
                () -> command.share(PATRICK, TestZoneIdentifiers.Zone.DeliaPond.id, ZoneSharing.EVERYONE))
                .getMessage();

        assertThat(missing).isEqualTo(strangers);
    }

    @Test
    void changeType_byOwner() {
        command.changeType(PATRICK, TestZoneIdentifiers.Zone.Box1.id, ZoneType.ORCHARD);

        assertThat(stored(TestZoneIdentifiers.Zone.Box1.id).type()).isEqualTo(ZoneType.ORCHARD);
    }

    @Test
    void changeType_byOther_isRefused() {
        assertThatThrownBy(() -> command.changeType(DELIA, TestZoneIdentifiers.Zone.Box1.id, ZoneType.ORCHARD))
                .isInstanceOf(NotZoneOwnerException.class);
    }

    @Test
    void share_everyone_thenPrivate() {
        ZoneId id = TestZoneIdentifiers.Zone.DeliaPond.id;

        command.share(DELIA, id, ZoneSharing.EVERYONE);
        assertThat(query.info().visibleTo(PATRICK).stream()).extracting(ZoneInfo::id).contains(id);

        command.share(DELIA, id, ZoneSharing.PRIVATE);
        assertThat(query.info().visibleTo(PATRICK).stream()).extracting(ZoneInfo::id).doesNotContain(id);
    }

    @Test
    void share_private_makesTheGalleryPrivate_andEveryone_publishesItAgain() {
        ZoneId backyard = TestZoneIdentifiers.Zone.Backyard.id;
        assertThat(galleryVisibility(backyard)).as("Backyard is shared with everyone")
                .containsOnly(Visibility.PUBLIC).hasSize(3);

        command.share(PATRICK, backyard, ZoneSharing.PRIVATE);
        assertThat(galleryVisibility(backyard)).containsOnly(Visibility.PRIVATE).hasSize(3);
        assertThat(galleryVisibility(TestZoneIdentifiers.Zone.Box1.id))
                .as("another zone's gallery is untouched").containsOnly(Visibility.PUBLIC);

        command.share(PATRICK, backyard, ZoneSharing.EVERYONE);
        assertThat(galleryVisibility(backyard)).containsOnly(Visibility.PUBLIC).hasSize(3);
    }

    @Test
    void share_everyone_whenPublishingFails_theZoneIsShared_andTheFailureIsCountedNotThrown() {
        ZoneId backyard = TestZoneIdentifiers.Zone.Backyard.id;
        command.share(PATRICK, backyard, ZoneSharing.PRIVATE);
        ZoneCommand failing = new ZoneCommandImpl(infoRepository, photoRepository,
                nte.get(ZoneCommand.PhotoCommand.class), new FailingVisibility(photoStore));

        failing.share(PATRICK, backyard, ZoneSharing.EVERYONE);

        assertThat(stored(backyard).sharing()).isEqualTo(ZoneSharing.EVERYONE);
        assertThat(galleryVisibility(backyard)).containsOnly(Visibility.PRIVATE);
        assertThat(nte.counts().violations("ZoneCommandImpl.share.photosShow")).hasSize(1);
        assertThat(nte.counts().violations("ZoneCommandImpl.share.photosHide")).isEmpty();
    }

    @Test
    void share_private_whenThePhotosCannotBeMadePrivate_leavesTheZoneShared_andRethrows() {
        ZoneId backyard = TestZoneIdentifiers.Zone.Backyard.id;
        ZoneCommand failing = new ZoneCommandImpl(infoRepository, photoRepository,
                nte.get(ZoneCommand.PhotoCommand.class), new FailingVisibility(photoStore));

        assertThatThrownBy(() -> failing.share(PATRICK, backyard, ZoneSharing.PRIVATE))
                .isInstanceOf(IllegalStateException.class);

        // never a private zone whose photos are public: the zone stays shared, the owner can try again
        assertThat(stored(backyard).sharing()).isEqualTo(ZoneSharing.EVERYONE);
        assertThat(galleryVisibility(backyard)).containsOnly(Visibility.PUBLIC);
        assertThat(nte.counts().violations("ZoneCommandImpl.share.photosHide")).hasSize(1);
        assertThat(nte.counts().violations("ZoneCommandImpl.share.photosShow")).isEmpty();
    }

    @Test
    void share_aStoredGalleryRowThatIsNotValid_isCountedAndLeftOut_andTheSharingStillGoesThrough() {
        ZoneId backyard = TestZoneIdentifiers.Zone.Backyard.id;
        List<ZonePhoto> rows = photoRepository.getByZone(backyard);
        ZonePhoto good = rows.getFirst();
        ZonePhoto bad = new ZonePhoto(rows.get(1).id(), backyard, null, rows.get(1).dateAdded(), rows.get(1).photo());
        ZoneRepository.PhotoRepository gallery = new InvalidGallery(photoRepository, List.of(good, bad));
        ZoneCommand withBadRow = new ZoneCommandImpl(infoRepository, gallery,
                nte.get(ZoneCommand.PhotoCommand.class), photoStore);

        withBadRow.share(PATRICK, backyard, ZoneSharing.PRIVATE);

        assertThat(stored(backyard).sharing()).isEqualTo(ZoneSharing.PRIVATE);
        assertThat(photoQuery.byId(good.photo()).orElseThrow().visibility()).isEqualTo(Visibility.PRIVATE);
        assertThat(photoQuery.byId(bad.photo()).orElseThrow().visibility()).isEqualTo(Visibility.PUBLIC);
        assertThat(nte.counts().violations("ZoneCommandImpl.share.photo.takenOn")).isNotEmpty();
    }

    private List<Visibility> galleryVisibility(ZoneId zone) {
        Set<PhotoId> ids = query.photos().forZone(zone).stream().map(ZonePhoto::photo).collect(Collectors.toSet());
        return photoQuery.byIds(ids).stream().map(Photo::visibility).toList();
    }

    @Test
    void share_byOther_isRefused() {
        assertThatThrownBy(() -> command.share(PATRICK, TestZoneIdentifiers.Zone.DeliaPond.id, ZoneSharing.EVERYONE))
                .isInstanceOf(NotZoneOwnerException.class);
    }

    @Test
    void nullArguments_areRefusedAndCounted() {
        assertThatThrownBy(() -> command.add(null, ZoneName.of("X"), ZoneType.BORDER))
                .isInstanceOf(InvariantViolationException.class).hasMessageContaining("owner");
        assertThatThrownBy(() -> command.add(PATRICK, null, ZoneType.BORDER))
                .isInstanceOf(InvariantViolationException.class).hasMessageContaining("name");
        assertThatThrownBy(() -> command.add(PATRICK, ZoneName.of("X"), null))
                .isInstanceOf(InvariantViolationException.class).hasMessageContaining("type");
        assertThatThrownBy(() -> command.rename(PATRICK, null, ZoneName.of("X")))
                .isInstanceOf(InvariantViolationException.class).hasMessageContaining("zone");
        assertThatThrownBy(() -> command.changeType(PATRICK, TestZoneIdentifiers.Zone.Box1.id, null))
                .isInstanceOf(InvariantViolationException.class).hasMessageContaining("type");
        assertThatThrownBy(() -> command.share(PATRICK, TestZoneIdentifiers.Zone.Box1.id, null))
                .isInstanceOf(InvariantViolationException.class).hasMessageContaining("sharing");
        assertThat(nte.counts().violationsUnder("ZoneCommandImpl.add")).hasSize(3);
        assertThat(nte.counts().violationsUnder("ZoneCommandImpl.rename")).isNotEmpty();
        assertThat(nte.counts().violationsUnder("ZoneCommandImpl.changeType")).isNotEmpty();
        assertThat(nte.counts().violationsUnder("ZoneCommandImpl.share")).isNotEmpty();
    }

    @Test
    void add_losingTheRaceForAName_isTheSameRefusalAsThePreCheck() {
        ZoneCommand racing = new ZoneCommandImpl(new MissesTheNameOnce(infoRepository), photoRepository,
                nte.get(ZoneCommand.PhotoCommand.class), photoStore);

        assertThatThrownBy(() -> racing.add(PATRICK, ZoneName.of("backyard"), ZoneType.BORDER))
                .isInstanceOf(ZoneNameTakenException.class);

        assertThat(nte.counts().violations("ZoneCommandImpl.add.nameFreeForOwner")).hasSize(1);
        assertThat(nte.counts().violations("ZoneCommandImpl.add.zoneExists")).isEmpty();
    }

    @Test
    void rename_losingTheRaceForAName_isTheSameRefusalAsThePreCheck() {
        ZoneCommand racing = new ZoneCommandImpl(new MissesTheNameOnce(infoRepository), photoRepository,
                nte.get(ZoneCommand.PhotoCommand.class), photoStore);

        assertThatThrownBy(() -> racing.rename(PATRICK, TestZoneIdentifiers.Zone.Box1.id, ZoneName.of("Backyard")))
                .isInstanceOf(ZoneNameTakenException.class);

        assertThat(nte.counts().violations("ZoneCommandImpl.rename.nameFreeForOwner")).hasSize(1);
        assertThat(stored(TestZoneIdentifiers.Zone.Box1.id).name()).isNotEqualTo(ZoneName.of("Backyard"));
    }

    /**
     * The info repository, whose first {@code findByOwnerAndName} finds nothing: as if the other zone was written
     * between the pre-check and the write, so the write meets the unique constraint.
     */
    private static final class MissesTheNameOnce implements ZoneRepository.InfoRepository {

        private final ZoneRepository.InfoRepository inner;
        private boolean missed;

        private MissesTheNameOnce(ZoneRepository.InfoRepository inner) {
            this.inner = inner;
        }

        @Override
        public @Nullable ZoneInfo findByOwnerAndName(NaturalistName owner, ZoneName name) {
            if (!missed) {
                missed = true;
                return null;
            }
            return inner.findByOwnerAndName(owner, name);
        }

        @Override
        public List<ZoneInfo> getAll() {
            return inner.getAll();
        }

        @Override
        public List<ZoneInfo> getVisibleTo(NaturalistName naturalist) {
            return inner.getVisibleTo(naturalist);
        }

        @Override
        public Optional<ZoneInfo> getByName(ZoneId name) {
            return inner.getByName(name);
        }

        @Override
        public List<ZoneInfo> getByEntityNameSet(Set<ZoneId> nameSet) {
            return inner.getByEntityNameSet(nameSet);
        }

        @Override
        public Page<ZoneInfo> getPage(PageRequest pageRequest) {
            return inner.getPage(pageRequest);
        }

        @Override
        public void insert(ZoneInfo entity) {
            inner.insert(entity);
        }

        @Override
        public void update(ZoneInfo entity) {
            inner.update(entity);
        }

        @Override
        public ZoneInfo save(ZoneInfo entity) {
            return inner.save(entity);
        }
    }

    /** A gallery whose read of a zone returns {@code rows}, one of them a stored row that is not valid. */
    private record InvalidGallery(ZoneRepository.PhotoRepository inner, List<ZonePhoto> rows)
            implements ZoneRepository.PhotoRepository {

        @Override
        public List<ZonePhoto> getByZone(ZoneId zone) {
            return rows;
        }

        @Override
        public void delete(ZonePhotoId id) {
            inner.delete(id);
        }

        @Override
        public Optional<ZonePhoto> getByName(ZonePhotoId name) {
            return inner.getByName(name);
        }

        @Override
        public List<ZonePhoto> getByEntityNameSet(Set<ZonePhotoId> nameSet) {
            return inner.getByEntityNameSet(nameSet);
        }

        @Override
        public Page<ZonePhoto> getPage(PageRequest pageRequest) {
            return inner.getPage(pageRequest);
        }

        @Override
        public void insert(ZonePhoto entity) {
            inner.insert(entity);
        }

        @Override
        public void update(ZonePhoto entity) {
            inner.update(entity);
        }

        @Override
        public ZonePhoto save(ZonePhoto entity) {
            return inner.save(entity);
        }
    }

    /** The photo store, whose visibility change fails: as if the photos' table could not be written. */
    private record FailingVisibility(PhotoCommand inner) implements PhotoCommand {

        @Override
        public PhotoId store(@Nullable NaturalistName owner, ImageUpload upload, Visibility visibility) {
            return inner.store(owner, upload, visibility);
        }

        @Override
        public void publish(PhotoId id) {
            inner.publish(id);
        }

        @Override
        public void setVisibility(Set<PhotoId> ids, Visibility visibility) {
            throw new IllegalStateException("boom");
        }

        @Override
        public void release(PhotoId id) {
            inner.release(id);
        }

        @Override
        public void releaseAll(Set<PhotoId> ids) {
            inner.releaseAll(ids);
        }
    }
}
