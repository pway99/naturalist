package com.naturalist.ecology.journal;

import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.StoryId;
import com.naturalist.ecology.StakeoutId;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.UnaryOperator;

/**
 * Writes, revises and deletes a naturalist's own stories. A story links only the writer's own sightings and
 * stakeouts: every link is checked in one read per kind, and a missing or foreign one is refused as
 * {@link EntryNotFoundException} before the repository sees the story.
 */
@DomainService
class EcologyStoryCommandImpl implements JournalCommand.StoryCommand {

    private static final Observer observer = Observer.forClass(EcologyStoryCommandImpl.class);
    private final JournalRepository.StoryRepository stories;
    private final JournalRepository.SightingRepository sightings;
    private final JournalRepository.StakeoutInfoRepository stakeouts;

    EcologyStoryCommandImpl(JournalRepository.StoryRepository stories, JournalRepository.SightingRepository sightings,
                            JournalRepository.StakeoutInfoRepository stakeouts) {
        this.stories = Objects.requireNonNull(stories, "stories");
        this.sightings = Objects.requireNonNull(sightings, "sightings");
        this.stakeouts = Objects.requireNonNull(stakeouts, "stakeouts");
    }

    @Override
    public StoryId write(NaturalistName naturalist, String title, String body, List<SightingId> linkedSightings,
                         List<StakeoutId> linkedStakeouts) {
        MethodObserver methodObserver = observer.forMethod("write");
        methodObserver.arguments(i -> i
                .identifier(naturalist, "naturalist")
                .notBlank(title, "title")
                .notBlank(body, "body")
                .entityIdCollection(linkedSightings, "linkedSightings")
                .entityIdCollection(linkedStakeouts, "linkedStakeouts"))
                .throwWhenInvalid();
        Story story = new Story(StoryId.create(), naturalist, title, body, linkedSightings, linkedStakeouts,
                Instant.now());
        methodObserver.state(s -> s.namedEntity(story, "story")).throwWhenInvalid();
        requireOwnLinks(methodObserver, story, naturalist);
        stories.insert(story);
        return story.id();
    }

    @Override
    public void revise(NaturalistName viewer, Story revised) {
        MethodObserver methodObserver = observer.forMethod("revise");
        methodObserver.arguments(i -> i
                .identifier(viewer, "viewer")
                .namedEntity(revised, "revised"))
                .throwWhenInvalid();
        Optional<Story> found = stories.getByName(revised.id());
        methodObserver.state(s -> s
                .isPresent(found, "entryFound")
                .when(found.isPresent(), c -> c
                        .isTrue(viewer.equals(found.get().writtenBy()), "ownedByViewer")))
                .throwWhenInvalid(EntryNotFoundException::new);
        Story stored = found.get();
        store(methodObserver, viewer, stored, revised);
    }

    @Override
    public void revise(NaturalistName viewer, StoryId id, UnaryOperator<Story> change) {
        MethodObserver methodObserver = observer.forMethod("revise");
        methodObserver.arguments(i -> i
                .identifier(viewer, "viewer")
                .entityId(id, "id")
                .notNull(change, "change"))
                .throwWhenInvalid();
        Optional<Story> found = stories.getByName(id);
        methodObserver.state(s -> s
                .isPresent(found, "entryFound")
                .when(found.isPresent(), c -> c
                        .isTrue(viewer.equals(found.get().writtenBy()), "ownedByViewer")))
                .throwWhenInvalid(EntryNotFoundException::new);
        Story stored = found.get();
        Story revised = change.apply(stored);
        methodObserver.state(s -> s.namedEntity(revised, "revised")).throwWhenInvalid();
        store(methodObserver, viewer, stored, revised);
    }

    private void store(MethodObserver methodObserver, NaturalistName viewer, Story stored, Story revised) {
        // the story keeps its id: a change that moves it is refused with the same answer as a stranger's id
        // and so does the writer, which is not the revision's to change
        methodObserver
                .state(s -> s
                        .isTrue(stored.id().equals(revised.id()), "idUnchanged")
                        .isTrue(stored.writtenBy().equals(revised.writtenBy()), "ownerUnchanged"))
                .throwWhenInvalid(EntryNotFoundException::new);
        requireOwnLinks(methodObserver, revised, viewer);
        stories.update(revised);
    }

    @Override
    public void delete(NaturalistName viewer, StoryId id) {
        MethodObserver methodObserver = observer.forMethod("delete");
        methodObserver.arguments(i -> i
                .identifier(viewer, "viewer")
                .entityId(id, "id"))
                .throwWhenInvalid();
        Optional<Story> found = stories.getByName(id);
        methodObserver.state(s -> s
                .isPresent(found, "entryFound")
                .when(found.isPresent(), c -> c
                        .isTrue(viewer.equals(found.get().writtenBy()), "ownedByViewer")))
                .throwWhenInvalid(EntryNotFoundException::new);
        stories.delete(id);
    }

    /** Every linked sighting and stakeout exists and is the writer's, read once per kind. */
    private void requireOwnLinks(MethodObserver methodObserver, Story story, NaturalistName writer) {
        Set<SightingId> sightingIds = new HashSet<>(story.sightings());
        List<Sighting> foundSightings = sightings.getByEntityNameSet(sightingIds);
        Set<StakeoutId> stakeoutIds = new HashSet<>(story.stakeouts());
        List<StakeoutInfo> foundStakeouts = stakeouts.getByEntityNameSet(stakeoutIds);
        methodObserver
                .state(s -> s
                        .isTrue(foundSightings.size() == sightingIds.size(), "linkedSightingsFound")
                        .isTrue(foundSightings.stream().allMatch(each -> writer.equals(each.observedBy())),
                                "linkedSightingsOwnedByWriter")
                        .isTrue(foundStakeouts.size() == stakeoutIds.size(), "linkedStakeoutsFound")
                        .isTrue(foundStakeouts.stream().allMatch(each -> writer.equals(each.observedBy())),
                                "linkedStakeoutsOwnedByWriter"))
                .throwWhenInvalid(EntryNotFoundException::new);
    }
}
