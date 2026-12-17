package com.naturalist.identification;

import com.naturalist.authority.eol.hierarchy.EolFinding;
import com.naturalist.authority.eol.hierarchy.EolPlacement;
import com.naturalist.authority.eol.hierarchy.EolProposedLineage;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Optional;

/**
 * Chooses the receiver that keeps an identification. With EOL's placement it is the receiver whose anchor
 * the placed lineage contains; without one it is the receiver whose anchor aliases name the class or
 * kingdom the model proposed. No match is a normal answer (the photo shows something no domain keeps);
 * two matches is a defect in the receivers' anchors.
 */
final class ReceiverRouting {

    private static final String CLASS_RANK = "class";
    private static final String KINGDOM_RANK = "kingdom";

    private static final Observer observer = Observer.forClass(ReceiverRouting.class);

    private ReceiverRouting() {
    }

    static Optional<IdentificationReceiver<?>> route(
            ProposedAnswer answer,
            @Nullable EolPlacement placement,
            List<IdentificationReceiver<?>> receivers) {
        MethodObserver methodObserver = observer.forMethod("route");
        methodObserver.arguments(i -> i
                .valueObject(answer, "answer")
                .readModelOrNull(placement, "placement")
                .notNull(receivers, "receivers")
                .noNullElements(receivers, "receivers"))
                .throwWhenInvalid();
        if (placement != null && placement.isPlaced()) {
            return route(placement, receivers);
        }
        List<IdentificationReceiver<?>> matching = receivers.stream()
                .filter(receiver -> namesAlias(answer.lineage(), receiver))
                .toList();
        methodObserver.state(s -> s
                .isTrue(matching.size() <= 1, "oneReceiverPerAnchor"))
                .throwWhenInvalid();
        return matching.stream().findFirst();
    }

    /** The receiver whose anchor the placed lineage of an EOL page contains; empty when none does. */
    static Optional<IdentificationReceiver<?>> route(
            EolPlacement placement,
            List<IdentificationReceiver<?>> receivers) {
        MethodObserver methodObserver = observer.forMethod("route");
        methodObserver.arguments(i -> i
                .readModel(placement, "placement")
                .whenNotNull(placement, c -> c.isTrue(placement.isPlaced(), "placement"))
                .notNull(receivers, "receivers")
                .noNullElements(receivers, "receivers"))
                .throwWhenInvalid();
        List<IdentificationReceiver<?>> matching = receivers.stream()
                .filter(receiver -> placement.lineageContains(receiver.anchor()))
                .toList();
        methodObserver.state(s -> s
                .isTrue(matching.size() <= 1, "oneReceiverPerAnchor"))
                .throwWhenInvalid();
        return matching.stream().findFirst();
    }

    /** True when EOL found the model's class or kingdom wrong for the lineage it placed the photo in. */
    static boolean classDisagrees(@Nullable EolPlacement placement) {
        observer.arguments("classDisagrees", i -> i.readModelOrNull(placement, "placement")).throwWhenInvalid();
        if (placement == null) {
            return false;
        }
        return placement.findings().stream()
                .anyMatch(finding -> finding.kind() == EolFinding.Kind.DISAGREES
                        && (CLASS_RANK.equals(NamedValues.value(finding.rank()))
                        || KINGDOM_RANK.equals(NamedValues.value(finding.rank()))));
    }

    private static boolean namesAlias(EolProposedLineage lineage, IdentificationReceiver<?> receiver) {
        return receiver.anchorAliases().stream()
                .anyMatch(alias -> isNamed(alias, lineage.className()) || isNamed(alias, lineage.kingdom()));
    }

    private static boolean isNamed(String alias, @Nullable String proposed) {
        return StringUtils.isNotBlank(proposed) && alias.equalsIgnoreCase(proposed.strip());
    }
}
