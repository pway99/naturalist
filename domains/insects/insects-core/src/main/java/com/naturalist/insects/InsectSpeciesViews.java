package com.naturalist.insects;

import com.naturalist.ddd.NamedValues;
import com.naturalist.insects.lifestage.AdultStage;
import com.naturalist.insects.lifestage.LifeStage;
import com.naturalist.insects.lifestage.StageChemistryRole;
import com.naturalist.observation.OrganismImage;
import com.naturalist.observation.OrganismObservation;
import com.naturalist.taxonomy.OrganismFeatureView;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Words a {@link InsectViews.RankPage} into the naturalist app's {@link InsectSpeciesView}. It reads nothing: every
 * fact comes from the page {@link InsectViewFactory} built, so the card answers what the console's species page
 * answers.
 */
final class InsectSpeciesViews {

    private InsectSpeciesViews() {
    }

    /** The card for a page whose insect has a species; {@code signedIn} tells an anonymous viewer from one who has collected nothing. */
    static InsectSpeciesView of(InsectViews.RankPage page, boolean signedIn) {
        Insect insect = page.insect();
        InsectSpeciesInfo species = Objects.requireNonNull(insect.species(), "species").info();
        List<LifeStage> stages = stagesOf(insect);
        return new InsectSpeciesView(
                "insects/" + NamedValues.value(species.name()),
                ranks(insect),
                insect.speciesDisplayName(),
                insect.binomial(),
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

    private static List<InsectCardRank> ranks(Insect insect) {
        List<InsectCardRank> ranks = new ArrayList<>();
        if (insect.order() != null) {
            InsectOrderInfo order = insect.order().info();
            ranks.add(new InsectCardRank("Order", NamedValues.value(order.name()), NamedValues.value(order.order())));
        }
        if (insect.family() != null) {
            InsectFamilyInfo family = insect.family().info();
            ranks.add(new InsectCardRank("Family", NamedValues.value(family.name()), NamedValues.value(family.family())));
        }
        if (insect.genus() != null) {
            InsectGenusInfo genus = insect.genus().info();
            ranks.add(new InsectCardRank("Genus", NamedValues.value(genus.name()), NamedValues.value(genus.genus())));
        }
        InsectSpeciesInfo species = Objects.requireNonNull(insect.species(), "species").info();
        ranks.add(new InsectCardRank("Species", NamedValues.value(species.name()), insect.binomial()));
        return List.copyOf(ranks);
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
