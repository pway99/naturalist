package com.naturalist.insects;

import com.naturalist.authority.eol.hierarchy.EolProposedLineage;
import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.NamedValues;
import com.naturalist.fieldnotes.Description;
import com.naturalist.identification.RankDescriptionWriter;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.apache.commons.lang3.StringUtils;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BiConsumer;

/**
 * Redescribes an order, family or genus whose description is still the placeholder: reads the rank, checks it, has
 * {@link InsectRankDescriber} write the description from EOL's facts for the rank's page, found by placing the lineage
 * the rank holds (its own name, its parent's, and Insecta), outside any transaction as it calls a model; saves a real
 * description, then cites the facts it states. Each refusal throws its own exception, counted at ERROR where it is
 * thrown, so a caller answers it from the type alone: {@link RankNotCataloguedException},
 * {@link DescriptionNotAPlaceholderException}, {@link DescriptionNotWrittenException} (EOL does not know the rank, or
 * the writer fell back to the placeholder: the rank keeps what it had and nothing is cited).
 */
@DomainService
class InsectDescriptionCommandImpl implements InsectCommand.DescriptionCommand {

    private static final Observer observer = Observer.forClass(InsectDescriptionCommandImpl.class);

    /** The class every insect rank sits in, which EOL's placement uses to tell homonyms apart. */
    private static final String INSECTA = "Insecta";

    /**
     * What the catalogue holds of a rank: its name for the writer, the lineage it holds, its description, and how to
     * save a new one.
     */
    private record Stored(String displayName, EolProposedLineage lineage, Description description,
                          BiConsumer<Description, MethodObserver> save) {
    }

    private final InsectRankDescriber describer;
    private final InsectQuery insectQuery;
    private final InsectCommand.OrderCommand orders;
    private final InsectCommand.FamilyCommand families;
    private final InsectCommand.GenusCommand genera;

    InsectDescriptionCommandImpl(InsectRankDescriber describer, InsectQuery insectQuery,
                                 InsectCommand.OrderCommand orders, InsectCommand.FamilyCommand families,
                                 InsectCommand.GenusCommand genera) {
        Objects.requireNonNull(describer, "describer");
        Objects.requireNonNull(insectQuery, "insectQuery");
        Objects.requireNonNull(orders, "orders");
        Objects.requireNonNull(families, "families");
        Objects.requireNonNull(genera, "genera");
        this.describer = describer;
        this.insectQuery = insectQuery;
        this.orders = orders;
        this.families = families;
        this.genera = genera;
    }

    @Override
    public Description redescribe(InsectRankName rank) {
        MethodObserver methodObserver = observer.forMethod("redescribe");
        methodObserver.arguments(i -> i
                .observable(rank, "rank")
                .isTrue(rank instanceof InsectOrderName || rank instanceof InsectFamilyName
                        || rank instanceof InsectGenusName, "rankDescribable"))
                .throwWhenInvalid();
        Optional<Stored> found = stored(rank);
        methodObserver.state(s -> s
                .isPresent(found, "rankCatalogued"))
                .throwWhenInvalid(RankNotCataloguedException::new);
        Stored stored = found.get();
        methodObserver.state(s -> s
                .isTrue(RankDescriptionWriter.isPlaceholder(stored.description()), "isPlaceholder"))
                .throwWhenInvalid(DescriptionNotAPlaceholderException::new);

        InsectRankDescriber.DescribedRank described = describer.describe(Map.of(rank, stored.displayName()),
                stored.lineage(), null).get(rank);
        // The placeholder states no fact and is no description: a refusal that throws, counted at ERROR under the
        // kind of rank.
        methodObserver.state(s -> s
                .isTrue(!Boolean.TRUE.equals(described.written().fallback()), descriptionWritten(rank)))
                .throwWhenInvalid(DescriptionNotWrittenException::new);

        Description description = described.written().description();
        stored.save().accept(description, methodObserver);
        // Cited after the description is saved: a citation never describes text that was not kept.
        describer.cite(rank, described.citations());
        return description;
    }

    private Optional<Stored> stored(InsectRankName rank) {
        return switch (rank) {
            case InsectOrderName order -> insectQuery.orders().getByName(order)
                    .map(info -> new Stored(info.displayName(), lineageOf(info), info.description(),
                            (description, methodObserver) -> {
                                // The record the save builds is observed before it is stored.
                                InsectOrderInfo updated = info.withDescription(description);
                                methodObserver.state(s -> s.namedEntity(updated, "orderInfo")).throwWhenInvalid();
                                orders.update(updated);
                            }));
            case InsectFamilyName family -> insectQuery.families().getByName(family)
                    .map(info -> new Stored(info.displayName(), lineageOf(info), info.description(),
                            (description, methodObserver) -> {
                                // The record the save builds is observed before it is stored.
                                InsectFamilyInfo updated = info.withDescription(description);
                                methodObserver.state(s -> s.namedEntity(updated, "familyInfo")).throwWhenInvalid();
                                families.update(updated);
                            }));
            case InsectGenusName genus -> insectQuery.genera().getByName(genus)
                    .map(info -> new Stored(info.displayName(), lineageOf(info), info.description(),
                            (description, methodObserver) -> {
                                // The record the save builds is observed before it is stored.
                                InsectGenusInfo updated = info.withDescription(description);
                                methodObserver.state(s -> s.namedEntity(updated, "genusInfo")).throwWhenInvalid();
                                genera.update(updated);
                            }));
            default -> Optional.empty();
        };
    }

    /** An order's lineage: Insecta and the order. */
    private static EolProposedLineage lineageOf(InsectOrderInfo order) {
        return new EolProposedLineage(null, INSECTA, NamedValues.value(order.order()), null, null, null);
    }

    /** A family's lineage: Insecta, its order (by the name the family holds) and the family. */
    private static EolProposedLineage lineageOf(InsectFamilyInfo family) {
        return new EolProposedLineage(null, INSECTA, scientific(family.orderName()), NamedValues.value(family.family()),
                null, null);
    }

    /** A genus's lineage: Insecta, its family (by the name the genus holds) and the genus. */
    private static EolProposedLineage lineageOf(InsectGenusInfo genus) {
        return new EolProposedLineage(null, INSECTA, null, scientific(genus.familyName()),
                NamedValues.value(genus.genus()), null);
    }

    /** A rank's scientific name from its slug: an order's or family's slug is its one-word name, lowercased. */
    private static String scientific(EntityName slug) {
        return StringUtils.capitalize(NamedValues.value(slug));
    }

    /** The counted name of a fallback, by the kind of rank: a few fixed names, never the rank's own. */
    private static String descriptionWritten(InsectRankName rank) {
        return switch (rank) {
            case InsectOrderName order -> "orderDescriptionWritten";
            case InsectFamilyName family -> "familyDescriptionWritten";
            default -> "genusDescriptionWritten";
        };
    }
}
