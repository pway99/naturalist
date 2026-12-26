package com.naturalist.insects;

import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;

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
        d.id = NamedValues.value(role.id()).toString();
        d.parentRank = role.parentName().rank().name();
        d.parentName = role.parentName().value();
        d.beneficial = role.beneficial();
        return d;
    }

    InsectFunctionalRole toEntity(Set<FunctionalGuild> guilds) {
        MethodObserver methodObserver = observer.forMethod("toEntity");
        Set<FunctionalGuild> guildsOrNone = methodObserver.arguments(i -> i
                .notNull(guilds, "guilds"))
                .observe(Level.WARN)
                .whenValid(() -> guilds)
                .otherwise(Set::of);
        methodObserver.state(s -> s.observable(this, "row")).observe(Level.WARN);
        return new InsectFunctionalRole(
                NamedValues.read(InsectFunctionalRoleId.class, id),
                InsectRankName.read(parentRank, parentName),
                guildsOrNone,
                beneficial);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .notBlank(id, "id")
                .notBlank(parentRank, "parentRank")
                .maxLength(parentRank, 16, "parentRank")
                .isTrue(InsectRankName.read(parentRank, parentName) != null, "isInsectRank")
                .kebabFormat(parentName, "parentName")
                .maxLength(parentName, 96, "parentName")
                .isTrue(NamedValues.read(InsectFunctionalRoleId.class, id) != null, "idIsUuid")
                .notNull(beneficial, "beneficial");
    }
}
