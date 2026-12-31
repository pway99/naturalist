package com.naturalist.insects;

import com.naturalist.catalog.DisplayName;
import com.naturalist.ddd.ReadModel;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Constraints;
import com.naturalist.taxonomy.ScientificName;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.function.Consumer;

/**
 * One species as the naturalist app's card shows it to one viewer (ADR-030 D4): its place in the tree, names, role, photos,
 * description, life stages and the stage-by-stage defence, where the adults drink, its field marks and its broods.
 * Words, not the catalogue's records: a field the card does not show is not here, and a catalogue change that does
 * not change the card does not change this. Built by {@link InsectViewQuery#speciesView}; never stored.
 *
 * @param id          {@code insects/<slug>}, the id the relationship graph gives the species
 * @param trees       the three tree rows of the console's context bar, its Linnaean ranks ending with the species'
 *                    own order, family, genus and species
 * @param guilds      the species' functional guilds in words ("Keystone", "Apex predator")
 * @param sightingNote the catalogue's own note on where and how it has been seen; not the viewer's journal
 * @param photos      the photos the card shows: the viewer's own first, then the newest; at most {@link #MAX_PHOTOS}
 * @param photoCount  how many photos the species has in all
 * @param stages      its life stages in the order they are lived
 */
public record InsectSpeciesView(
        String id,
        InsectTrees trees,
        DisplayName commonName,
        ScientificName scientificName,
        String kindLabel,
        List<String> guilds,
        boolean beneficial,
        Description description,
        @Nullable String sightingNote,
        List<InsectCardPhoto> photos,
        int photoCount,
        List<InsectCardStage> stages,
        @Nullable InsectCardDefence defence,
        List<InsectCardLink> nectarSources,
        List<InsectCardFieldMarks> fieldMarks,
        @Nullable InsectCardBroods broods,
        InsectCardViewer viewer
) implements ReadModel {

    /** The most photos one card carries; {@link #photoCount} says how many there are. */
    public static final int MAX_PHOTOS = 12;

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notBlank(id, "id")
                .readModel(trees, "trees")
                .namedValue(commonName, "commonName")
                .namedValue(scientificName, "scientificName")
                .notBlank(kindLabel, "kindLabel")
                .noNullElements(guilds, "guilds")
                .valueObject(description, "description")
                .observableCollection(photos, "photos")
                .atLeast(photoCount, photos == null ? 0 : photos.size(), "photoCount")
                .isTrue(photos == null || photos.size() <= MAX_PHOTOS, "photosWithinMax")
                .observableCollection(stages, "stages")
                .readModelOrNull(defence, "defence")
                .observableCollection(nectarSources, "nectarSources")
                .observableCollection(fieldMarks, "fieldMarks")
                .readModelOrNull(broods, "broods")
                .valueObject(viewer, "viewer");
    }
}
