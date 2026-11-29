package com.naturalist.naturalist;

import com.naturalist.account.AccountName;
import com.naturalist.exception.EntityNotFoundException;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;

import org.jspecify.annotations.Nullable;

import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Plain {@code @DomainService} write command (ADR-010 style; mirrors {@code AccountCommandImpl}).
 * {@link #create} mints a fresh, opaque {@link NaturalistName} and links the new ecological
 * record to an already-existing {@link AccountName} — this command never creates or validates
 * accounts itself, it only records the link. {@link #rename} changes only {@code publicHandle};
 * the opaque {@link NaturalistName} key is immutable and never crosses this command.
 */
@DomainService
class NaturalistCommandImpl implements NaturalistCommand {

    private static final Observer observer = Observer.forClass(NaturalistCommandImpl.class);

    private final NaturalistRepository.NaturalistEntityRepository naturalists;

    NaturalistCommandImpl(NaturalistRepository.NaturalistEntityRepository naturalists) {
        this.naturalists = Objects.requireNonNull(naturalists, "naturalists");
    }

    @Override
    public NaturalistName create(AccountName account,
                                 String publicHandle,
                                 String givenName,
                                 @Nullable String familyName,
                                 NaturalistRole role,
                                 EcologicalStage stage,
                                 @Nullable String notes) {
        MethodObserver methodObserver = observer.forMethod("create");
        methodObserver.arguments(i -> i
                .entityName(account, "account")
                .notBlank(publicHandle, "publicHandle")
                .notBlank(givenName, "givenName")
                .notNull(role, "role")
                .notNull(stage, "stage"))
                .throwWhenInvalid();

        NaturalistName name = NaturalistName.create();
        Naturalist naturalist = new Naturalist(
                name, account, publicHandle, givenName, familyName, role, stage, notes);
        methodObserver.state(i -> i.namedEntity(naturalist, "naturalist"))
                .throwWhenInvalid();
        naturalists.insert(naturalist);
        return name;
    }

    @Override
    public void rename(NaturalistName name, String newPublicHandle) {
        MethodObserver methodObserver = observer.forMethod("rename");
        methodObserver.arguments(i -> i
                .entityName(name, "name")
                .notBlank(newPublicHandle, "newPublicHandle"))
                .throwWhenInvalid();

        Optional<Naturalist> existing = naturalists.getByName(name);
        methodObserver.state(i -> i.isTrue(existing.isPresent(), "naturalistExists"))
                .observe(Level.WARN);
        Naturalist renamed = existing
                .orElseThrow(() -> new EntityNotFoundException(name))
                .withPublicHandle(newPublicHandle);
        methodObserver.state(i -> i.namedEntity(renamed, "renamed"))
                .throwWhenInvalid();
        naturalists.update(renamed);
    }

    @Override
    public int deleteForAccounts(Set<AccountName> accounts) {
        observer.arguments("deleteForAccounts", i -> i.entityNameCollection(accounts, "accounts"))
                .throwWhenInvalid();
        return naturalists.deleteByAccounts(accounts);
    }
}
