package com.naturalist.insects;

import com.naturalist.ddd.Enums;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.persistence.Fk;

import java.util.function.Consumer;

/**
 * Child row for one member of an {@link InsectFunctionalRole}'s {@code Set<FunctionalGuild>}. The
 * reference is the parent's own surrogate UUID ({@code role_id}), which is known before insert — so
 * the row is inserted directly with {@code role_id = #{roleId}::uuid}, no nested-select.
 * {@link FunctionalGuild} is an enum stored by constant name.
 */
@DboSchema(table = "insect_functional_role_guild", primaryKey = "role_id,guild",
        foreignKeys = @Fk(columns = "role_id", references = "insect_functional_role(id)"),
        entity = InsectFunctionalRole.class)
final class InsectFunctionalRoleGuildDbo implements Dbo {
    String roleId;  // the owning functional-role's own UUID as text; mapper casts it (::uuid)
    String guild;   // FunctionalGuild enum constant name

    private static final Observer observer = Observer.forClass(InsectFunctionalRoleGuildDbo.class);

    static InsectFunctionalRoleGuildDbo from(String roleId, FunctionalGuild guild) {
        observer.arguments("from", i -> i
                .notBlank(roleId, "roleId")
                .notNull(guild, "guild"))
                .throwWhenInvalid();
        InsectFunctionalRoleGuildDbo d = new InsectFunctionalRoleGuildDbo();
        d.roleId = roleId;
        d.guild = guild.name();
        return d;
    }

    FunctionalGuild toGuild() {
        observer.state("toGuild", s -> s.observable(this, "row")).observe(Level.WARN);
        return Enums.named(FunctionalGuild.class, guild);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .notBlank(roleId, "roleId")
                .notBlank(guild, "guild")
                .maxLength(guild, 24, "guild")
                .enumValue(guild, FunctionalGuild.class, "guild");
    }
}
