package com.naturalist.ecology.console;

import com.naturalist.catalog.DomainId;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;

import java.util.Map;
import java.util.Optional;

/**
 * Which column of a zone's network a participant's domain draws in: the one list in ecology that says a domain is
 * plants, visitors or neither. Adding an organism domain (microbes, worms) is one line here, and one more for its node
 * kind. The values are the {@link DomainId#value()} slugs and the {@code NodeSummary.kind()} strings, since this
 * console reads none of those domains' apis.
 */
public final class NetworkSides {

    private static final Observer observer = Observer.forClass(NetworkSides.class);

    /** The plant column, the visitor column, or off the board in "also recorded". */
    public enum NetworkSide {
        PLANT, VISITOR, ALSO_RECORDED
    }

    private static final Map<String, NetworkSide> SIDES = Map.of(
            "plants", NetworkSide.PLANT,
            "insects", NetworkSide.VISITOR,
            "arachnids", NetworkSide.VISITOR,
            "vertebrates", NetworkSide.VISITOR,
            "chemistry", NetworkSide.ALSO_RECORDED,
            "soil", NetworkSide.ALSO_RECORDED);

    /**
     * The node kinds that are organisms, and their column. A domain describes other entries too (the plants domain's
     * garden programs, chemistry's compounds); those are never plants or visitors.
     */
    private static final Map<String, NetworkSide> ORGANISM_KINDS = Map.of(
            "plant", NetworkSide.PLANT,
            "insect", NetworkSide.VISITOR,
            "arachnid", NetworkSide.VISITOR,
            "vertebrate", NetworkSide.VISITOR);

    private NetworkSides() {
    }

    /**
     * The side of {@code domain}. A domain on no list is ALSO_RECORDED and counted at WARN as
     * {@code unlistedDomain}: a new organism domain that needs adding here.
     */
    public static NetworkSide sideOf(DomainId domain) {
        observer.arguments("sideOf", i -> i
                .valueObject(domain, "domain")
                .whenNotNull(domain, d -> d.notBlank(domain.value(), "domainValue")))
                .throwWhenInvalid();
        NetworkSide side = SIDES.get(domain.value());
        if (side == null) {
            observer.refused("sideOf", "unlistedDomain").observe(Level.WARN);
            return NetworkSide.ALSO_RECORDED;
        }
        return side;
    }

    /**
     * The column of an entry the catalogue describes as {@code kind}: a plant or a visitor, or empty for any other kind
     * (a garden program, a compound), which is never offered as a plant or visitor to watch for.
     */
    public static Optional<NetworkSide> organismSideOf(String kind) {
        observer.arguments("organismSideOf", i -> i
                .notNull(kind, "kind"))
                .throwWhenInvalid();
        return Optional.ofNullable(ORGANISM_KINDS.get(kind));
    }
}
