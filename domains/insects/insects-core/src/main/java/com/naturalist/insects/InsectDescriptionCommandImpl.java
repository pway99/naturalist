package com.naturalist.insects;

import com.naturalist.fieldnotes.Description;
import com.naturalist.identification.RankDescriptionWriter;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;

import java.util.Objects;
import java.util.Optional;
import java.util.function.BiConsumer;

/**
 * Redescribes an order, family or genus whose description is still the placeholder: reads the rank, checks it, has
 * {@link InsectRankDescriber} write the description from the authority's facts (outside any transaction, as it calls a
 * model), saves a real description, then cites the facts it states. A description that fell back to the placeholder
 * is refused: the rank keeps what it had and nothing is cited.
 */
@DomainService
class InsectDescriptionCommandImpl implements InsectCommand.DescriptionCommand {

    private static final Observer observer = Observer.forClass(InsectDescriptionCommandImpl.class);

    /** What the catalogue holds of a rank: its name for the writer, its description, and how to save a new one. */
    private record Stored(String displayName, Description description, BiConsumer<Description, MethodObserver> save) {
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
                .throwWhenInvalid();
        Stored stored = found.get();
        methodObserver.state(s -> s
                .isTrue(RankDescriptionWriter.isPlaceholder(stored.description()), "isPlaceholder"))
                .throwWhenInvalid();

        InsectRankDescriber.DescribedRank described = describer.describe(rank, stored.displayName());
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
                    .map(info -> new Stored(info.displayName(), info.description(),
                            (description, methodObserver) -> {
                                // The record the save builds is observed before it is stored.
                                InsectOrderInfo updated = info.withDescription(description);
                                methodObserver.state(s -> s.namedEntity(updated, "orderInfo")).throwWhenInvalid();
                                orders.update(updated);
                            }));
            case InsectFamilyName family -> insectQuery.families().getByName(family)
                    .map(info -> new Stored(info.displayName(), info.description(),
                            (description, methodObserver) -> {
                                // The record the save builds is observed before it is stored.
                                InsectFamilyInfo updated = info.withDescription(description);
                                methodObserver.state(s -> s.namedEntity(updated, "familyInfo")).throwWhenInvalid();
                                families.update(updated);
                            }));
            case InsectGenusName genus -> insectQuery.genera().getByName(genus)
                    .map(info -> new Stored(info.displayName(), info.description(),
                            (description, methodObserver) -> {
                                // The record the save builds is observed before it is stored.
                                InsectGenusInfo updated = info.withDescription(description);
                                methodObserver.state(s -> s.namedEntity(updated, "genusInfo")).throwWhenInvalid();
                                genera.update(updated);
                            }));
            default -> Optional.empty();
        };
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
