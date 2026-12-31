package com.naturalist.insects;

import com.naturalist.clades.CladeName;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.insects.lifestage.Ametabolous;
import com.naturalist.insects.lifestage.Hemimetabolous;
import com.naturalist.insects.lifestage.Holometabolous;
import com.naturalist.insects.lifestage.InsectLifeStages;
import com.naturalist.insects.lifestage.Metaboly;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observation.OrganismImage;
import com.naturalist.photos.PhotoId;
import com.naturalist.taxonomy.ScientificName;
import org.jspecify.annotations.Nullable;

import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Builds the naturalist app's {@link InsectOrdersView}: the tree rows down to Class Insecta and a page of orders, each
 * in words. Reads the page of orders, their galleries in one batched read, and the tree of life's snapshot (the rows
 * and each order's metamorphosis), which costs no read.
 */
final class InsectOrdersViews {

    private static final Observer observer = Observer.forClass(InsectOrdersViews.class);

    private final InsectQuery insectQuery;
    private final InsectLifeStages lifeStages;
    private final InsectTreeBuilder trees;

    InsectOrdersViews(InsectQuery insectQuery, InsectLifeStages lifeStages, InsectTreeBuilder trees) {
        this.insectQuery = insectQuery;
        this.lifeStages = lifeStages;
        this.trees = trees;
    }

    /** The screen for the page of orders {@code request} names. */
    InsectOrdersView of(PageRequest request) {
        MethodObserver methodObserver = observer.forMethod("of");
        methodObserver.arguments(i -> i
                .criteria(request, "request"))
                .throwWhenInvalid();
        Page<InsectOrderInfo> page = insectQuery.orders().findPage(request);
        List<InsectOrderInfo> orders = page.content().stream()
                // an order that breaks its invariants is left off the list: counted, our catalogue to fix
                .filter(methodObserver.validState(Level.WARN, (s, order) -> s
                        .namedEntity(order, "order")))
                .toList();
        Set<InsectRankName> names = orders.stream()
                .map(InsectOrderInfo::name)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        InsectEntityCollections.ImageGallery gallery = names.isEmpty()
                ? InsectEntityCollections.ImageGallery.of(List.of())
                : insectQuery.images().forRankHierarchies(names);
        // one resolution per placement: several orders share a clade (holometabola)
        Map<@Nullable CladeName, Optional<Metaboly>> metaboly = new HashMap<>();
        List<InsectOrderCard> cards = orders.stream()
                .map(order -> card(order, gallery, metaboly.computeIfAbsent(order.placedIn(),
                        placedIn -> lifeStages.metabolyOf(order.placedIn()))))
                .toList();
        return new InsectOrdersView(trees.forCatalogue(), cards, page.pageNumber(), page.hasNext());
    }

    private static InsectOrderCard card(InsectOrderInfo order, InsectEntityCollections.ImageGallery gallery,
                                        Optional<Metaboly> metaboly) {
        return new InsectOrderCard("insects/" + NamedValues.value(order.name()), order.name(), commonName(order.commonNames()),
                ScientificName.of(NamedValues.value(order.order())), order.description(),
                metaboly.map(InsectOrdersViews::growth).orElse(null),
                photo(gallery.forEntity(order.name())));
    }

    /** The alphabetically first common name, as {@link InsectOrderInfo#displayName()} picks it; null when it has none. */
    private static @Nullable String commonName(@Nullable Set<CommonName> names) {
        if (names == null) {
            return null;
        }
        return names.stream()
                .filter(Objects::nonNull)
                .map(CommonName::label)
                .filter(label -> label != null && !label.isBlank())
                .min(String.CASE_INSENSITIVE_ORDER.thenComparing(Comparator.naturalOrder()))
                .orElse(null);
    }

    /** The newest photo in the order's gallery, or null when it has none. */
    private static @Nullable PhotoId photo(InsectEntityCollections.ImageCollection images) {
        return images.stream()
                .filter(Objects::nonNull)
                .filter(image -> image.photo() != null && image.dateAdded() != null)
                .max(Comparator.comparing(OrganismImage::dateAdded))
                .map(OrganismImage::photo)
                .orElse(null);
    }

    private static InsectOrderGrowth growth(Metaboly metaboly) {
        List<String> stages = metaboly.stages().stream().map(LifeStageKind::slug).toList();
        return switch (metaboly) {
            case Holometabolous complete -> new InsectOrderGrowth("complete", "Four stages", stages);
            case Hemimetabolous gradual -> new InsectOrderGrowth("gradual", "Gradual", stages);
            case Ametabolous none -> new InsectOrderGrowth("none", "No metamorphosis", stages);
        };
    }
}
