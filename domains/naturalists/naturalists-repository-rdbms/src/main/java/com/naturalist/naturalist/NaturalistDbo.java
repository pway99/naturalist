package com.naturalist.naturalist;

import com.naturalist.account.AccountName;
import com.naturalist.ddd.Enums;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import org.apache.commons.lang3.StringUtils;

import java.util.function.Consumer;

@DboSchema(table = "naturalist", primaryKey = "id", unique = {"name", "public_handle"}, entity = Naturalist.class)
final class NaturalistDbo implements Dbo {
    Long id;              // null before insert; DB identity fills it
    String name;
    String accountName;
    String publicHandle;
    String givenName;
    String familyName;   // nullable
    String role;
    String stage;
    String notes;         // nullable

    private static final Observer observer = Observer.forClass(NaturalistDbo.class);

    static NaturalistDbo from(Naturalist naturalist) {
        observer.arguments("from", i -> i.namedEntity(naturalist, "naturalist"))
                .throwWhenInvalid();
        NaturalistDbo d = new NaturalistDbo();
        d.name = NamedValues.value(naturalist.name());
        d.accountName = NamedValues.value(naturalist.account());
        d.publicHandle = naturalist.publicHandle();
        d.givenName = naturalist.givenName();
        d.familyName = naturalist.familyName();
        d.role = naturalist.role().name();
        d.stage = naturalist.stage().name();
        d.notes = naturalist.notes();
        return d;
    }

    Naturalist toEntity() {
        observer.state("toEntity", s -> s.observable(this, "row"))
                .observe(Level.WARN);
        return new Naturalist(
                NaturalistName.of(name),
                AccountName.of(accountName),
                publicHandle,
                givenName,
                StringUtils.defaultIfBlank(familyName, null),
                Enums.named(NaturalistRole.class, role),
                Enums.named(EcologicalStage.class, stage),
                notes);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .kebabFormat(name, "name")
                .maxLength(name, 64, "name")
                .kebabFormat(accountName, "accountName")
                .maxLength(accountName, 64, "accountName")
                .notBlank(publicHandle, "publicHandle")
                .maxLength(publicHandle, Naturalist.MAX_PUBLIC_HANDLE_LENGTH, "publicHandle")
                .notBlank(givenName, "givenName")
                .maxLength(givenName, Naturalist.MAX_GIVEN_NAME_LENGTH, "givenName")
                .maxLength(familyName, Naturalist.MAX_FAMILY_NAME_LENGTH, "familyName")
                .notBlank(role, "role")
                .maxLength(role, 32, "role")
                .enumValue(role, NaturalistRole.class, "role")
                .notBlank(stage, "stage")
                .maxLength(stage, 32, "stage")
                .enumValue(stage, EcologicalStage.class, "stage");
    }
}
