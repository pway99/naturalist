package com.naturalist.insects;

import com.naturalist.catalog.DisplayName;
import com.naturalist.ddd.NamedValues;
import com.naturalist.insects.lifestage.AdultStage;
import com.naturalist.insects.lifestage.LifeStage;
import com.naturalist.insects.lifestage.StageChemistryRole;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observation.OrganismImage;
import com.naturalist.observation.OrganismObservation;
import com.naturalist.taxonomy.OrganismFeatureView;
import com.naturalist.taxonomy.ScientificName;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Builds the naturalist app's {@link InsectSpeciesView}: a species' {@link InsectViews.RankPage} and the tree rows
 * {@link InsectTreeBuilder} builds for it, in words. Every fact comes from the page {@link InsectViewFactory} builds, so
 * the card answers what the console's species page answers.
 */
final class InsectSpeciesViews {

    private static final Observer observer = Observer.forClass(InsectSpeciesViews.class);

    private final InsectViewFactory viewFactory;
    private final InsectTreeBuilder trees;

    InsectSpeciesViews(InsectViewFactory viewFactory, InsectTreeBuilder trees) {
        this.viewFactory = viewFactory;
        this.trees = trees;
    }

    /** The card of {@code species} as {@code viewer} sees it; empty when the catalogue does not hold it. */
    Optional<InsectSpeciesView> of(InsectSpeciesName species, @Nullable NaturalistName viewer) {
        MethodObserver methodObserver = observer.forMethod("of");
        methodObserver.arguments(i -> i
                .entityName(species, "species")
                .entityNameOrNull(viewer, "viewer"))
                .throwWhenInvalid();
        Optional<InsectViews.RankPage> page = viewFactory.buildRankPage(species, viewer);
        // a species page always carries its species; one that does not is a defect of the factory, not of the caller
        if (page.isPresent() && methodObserver.state(s -> s
                .notNull(page.get().insect().species(), "speciesPresent"))
                .observe(Level.WARN)
                .isNotValid()) {
            return Optional.empty();
        }
        return page.map(found -> card(found, viewer != null, trees.forSpecies(found.insect())));
    }

    /**
     * The card for a page whose insect has a species, with the tree rows {@code trees} built for it; {@code signedIn}
     * tells an anonymous viewer from one who has collected nothing.
     */
    private static InsectSpeciesView card(InsectViews.RankPage page, boolean signedIn, InsectTrees trees) {
        Insect insect = page.insect();
        InsectSpeciesInfo species = insect.species().info();
        List<LifeStage> stages = stagesOf(insect);
        return new InsectSpeciesView(
                "insects/" + NamedValues.value(species.name()),
                trees,
                DisplayName.of(insect.speciesDisplayName()),
                ScientificName.of(insect.binomial()),
                "Insect",
                guilds(insect.role()),
                insect.role() != null && Boolean.TRUE.equals(insect.role().beneficial()),
                species.description(),
                species.sightingNotes(),
                photos(insect, page.viewer()).stream().limit(InsectSpeciesView.MAX_PHOTOS).toList(),
                (int) insect.observations().stream().count(),
                stages.stream().map(InsectSpeciesViews::stage).toList(),
                defence(species.chemicalDefense()),
                nectarSources(stages),
                fieldMarks(insect.features()),
                broods(species.voltinism()),
                viewer(page.viewer(), signedIn));
    }

    private static List<String> guilds(@Nullable InsectFunctionalRole role) {
        if (role == null || role.guilds() == null) return List.of();
        return role.guilds().stream().filter(Objects::nonNull).sorted().map(InsectSpeciesViews::words).toList();
    }

    /** The viewer's own photos first, latest seen first; then the rest, newest first. */
    private static List<InsectCardPhoto> photos(Insect insect, InsectViews.Viewer viewer) {
        Set<InsectImageId> own = viewer.ownImages().stream().map(OrganismImage::id).collect(Collectors.toSet());
        Map<InsectImageId, OrganismObservation<InsectObservationId, InsectRankName>> seen = viewer.ownObservationByImage();
        List<InsectCardPhoto> photos = new ArrayList<>();
        insect.observations().stream().filter(Objects::nonNull).forEach(image -> {
            OrganismObservation<InsectObservationId, InsectRankName> observation = seen.get(image.id());
            boolean yours = own.contains(image.id());
            photos.add(new InsectCardPhoto(image.photo(), image.dateAdded(), yours,
                    yours && observation != null ? observation.observedOn() : null));
        });
        Comparator<InsectCardPhoto> newest = Comparator.comparing(
                (InsectCardPhoto photo) -> photo.observedOn() != null ? photo.observedOn() : photo.added(),
                Comparator.<Instant>reverseOrder());
        photos.sort(Comparator.comparing((InsectCardPhoto photo) -> !photo.yours()).thenComparing(newest));
        return photos;
    }

    /**
     * One stage of each kind, in the order they are lived; where the catalogue places a kind at more than one rank,
     * the most specific wins (species over genus over family over order).
     */
    private static List<LifeStage> stagesOf(Insect insect) {
        Map<LifeStageKind, LifeStage> byKind = new EnumMap<>(LifeStageKind.class);
        insect.lifeStages().stream()
                .filter(Objects::nonNull)
                .filter(stage -> stage.kind() != null)
                .forEach(stage -> byKind.merge(stage.kind(), stage,
                        (held, next) -> specificity(next) < specificity(held) ? next : held));
        return List.copyOf(byKind.values());
    }

    private static int specificity(LifeStage stage) {
        return switch (stage.parentName()) {
            case InsectSpeciesName ignored -> 0;
            case InsectGenusName ignored -> 1;
            case InsectFamilyName ignored -> 2;
            case null, default -> 3;
        };
    }

    private static InsectCardStage stage(LifeStage stage) {
        StageChemistryRole role = stage.chemistryRole();
        InsectCardStageDefence defence = role == null ? null : new InsectCardStageDefence(words(role.role()),
                role.notes(), role.compounds().stream()
                        .filter(Objects::nonNull)
                        .map(compound -> link("chemistry", NamedValues.value(compound)))
                        .toList());
        return new InsectCardStage(stage.kind().slug(), capitalised(stage.kind().slug()), stage.description(),
                defence);
    }

    private static @Nullable InsectCardDefence defence(InsectSpeciesInfo.@Nullable ChemicalDefense defence) {
        return defence == null ? null
                : new InsectCardDefence(defence.mechanism(), defence.sourceCompounds(), defence.aposematicSignal());
    }

    private static List<InsectCardLink> nectarSources(List<LifeStage> stages) {
        return stages.stream()
                .filter(AdultStage.class::isInstance)
                .map(AdultStage.class::cast)
                .filter(adult -> adult.nectarSources() != null)
                .flatMap(adult -> adult.nectarSources().stream())
                .filter(Objects::nonNull)
                .map(plant -> link("plants", NamedValues.value(plant)))
                .toList();
    }

    private static List<InsectCardFieldMarks> fieldMarks(
            @Nullable OrganismFeatureView<InsectRankName, InsectFeature> features) {
        if (features == null || features.groups() == null) return List.of();
        return features.groups().stream()
                .filter(Objects::nonNull)
                .filter(group -> group.rank() != null && group.features() != null)
                .map(group -> new InsectCardFieldMarks(words(group.rank().rank()), capitalised(group.rank().value()),
                        group.features().stream()
                                .filter(Objects::nonNull)
                                .map(InsectFeature::value)
                                .filter(Objects::nonNull)
                                .toList()))
                .toList();
    }

    private static InsectCardBroods broods(InsectSpeciesInfo.@Nullable Voltinism voltinism) {
        return voltinism == null || voltinism.pattern() == null ? null
                : new InsectCardBroods(words(voltinism.pattern()), voltinism.notes());
    }

    private static InsectCardViewer viewer(InsectViews.Viewer viewer, boolean signedIn) {
        if (!signedIn) return new InsectCardViewer(false, null);
        return new InsectCardViewer(true, viewer.isAnswered() ? Boolean.TRUE.equals(viewer.collected()) : null);
    }

    private static InsectCardLink link(String domain, String slug) {
        return new InsectCardLink(domain + "/" + slug, capitalised(slug.replace('-', ' ')));
    }

    /** An enum constant in words: {@code APEX_PREDATOR} is "Apex predator". */
    private static String words(Enum<?> constant) {
        return capitalised(constant.name().toLowerCase(Locale.ROOT).replace('_', ' '));
    }

    private static String capitalised(String text) {
        return text.isEmpty() ? text : text.substring(0, 1).toUpperCase(Locale.ROOT) + text.substring(1);
    }
}
