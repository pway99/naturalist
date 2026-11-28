package com.naturalist.insects;

import com.naturalist.ddd.NamedValues;
import com.naturalist.ddd.Enums;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.taxonomy.LinealRank;

import java.util.Set;
import java.util.function.Consumer;

/**
 * Parent row of {@link InsectFunctionalRole} — a surrogate-UUID {@code Entity} keyed by
 * {@link InsectFunctionalRoleId}. The polymorphic {@link InsectRankName} it describes splits into a
 * {@code parent_rank} discriminator plus a {@code parent_name} slug (no FK — it spans five rank
 * tables), rebuilt in-module as the {@link InsectRankName} permit its rank names (null for any other
 * rank). The non-empty
 * {@code Set<FunctionalGuild>} becomes the {@link InsectFunctionalRoleGuildDbo} child table, loaded
 * in one batched query and passed to {@link #toEntity(Set)}.
 *
 * <p>Unlike the plant ecological role's composite unique, {@code parent_name} is a <em>single-column</em>
 * {@code UNIQUE} here (one role record per organism) — so it is declared in {@code @DboSchema.unique}
 * and the drift validator checks it.
 */
@DboSchema(table = "insect_functional_role", primaryKey = "id", unique = {"parent_name"},
        entity = InsectFunctionalRole.class)
final class InsectFunctionalRoleDbo implements Dbo {
    String id;          // the InsectFunctionalRoleId's UUID as text; mapper casts it (::uuid)
    String parentRank;  // ORDER|FAMILY|GENUS|SPECIES|SUBSPECIES — parentName.rank().name()
    String parentName;  // rank-name slug (polymorphic, no FK) — parentName.value()
    Boolean beneficial;

    private static final Observer observer = Observer.forClass(InsectFunctionalRoleDbo.class);

    static InsectFunctionalRoleDbo from(InsectFunctionalRole role) {
        observer.arguments("from", i -> i
                .namedEntity(role, "role"))
                .throwWhenInvalid();
        InsectFunctionalRoleDbo d = new InsectFunctionalRoleDbo();
        d.id = role.id().value().toString();
        d.parentRank = role.parentName().rank().name();
        d.parentName = role.parentName().value();
        d.beneficial = role.beneficial();
        return d;
    }

    InsectFunctionalRole toEntity(Set<FunctionalGuild> guilds) {
        MethodObserver methodObserver = observer.forMethod("toEntity");
        methodObserver.arguments(i -> i
                .notNull(guilds, "guilds"))
                .throwWhenInvalid();
        methodObserver.state(s -> s.observable(this, "row")).observe(Level.WARN);
        return new InsectFunctionalRole(
                NamedValues.read(InsectFunctionalRoleId.class, id),
                parentRankName(),
                guilds,
                beneficial);
    }

    /**
     * The parent's typed name, or null when {@code parentRank} names no rank {@link InsectRankName}
     * accepts. Never throws: an invalid slug is handed on inside the name for the consumer to observe.
     */
    private InsectRankName parentRankName() {
        LinealRank rank = Enums.named(LinealRank.class, parentRank);
        if (rank == null) return null;
        return switch (rank) {
            case ORDER -> InsectOrderName.of(parentName);
            case FAMILY -> InsectFamilyName.of(parentName);
            case GENUS -> InsectGenusName.of(parentName);
            case SPECIES -> InsectSpeciesName.of(parentName);
            case SUBSPECIES -> InsectSubspeciesName.of(parentName);
            case KINGDOM, PHYLUM, CLASS -> null;
        };
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .notBlank(id, "id")
                .notBlank(parentRank, "parentRank")
                .maxLength(parentRank, 16, "parentRank")
                .isTrue(isInsectRank(parentRank), "isInsectRank")
                .kebabFormat(parentName, "parentName")
                .maxLength(parentName, 96, "parentName")
                .isTrue(NamedValues.read(InsectFunctionalRoleId.class, id) != null, "idIsUuid")
                .notNull(beneficial, "beneficial");
    }

    /** Whether {@code value} names one of the five ranks {@link InsectRankName} accepts; null does not. */
    private static boolean isInsectRank(String value) {
        return InsectRankName.isInsectRank(Enums.named(LinealRank.class, value));
    }
}
