package com.naturalist.account;

import com.naturalist.data.AbstractEntityRepository;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.EntityNotFoundException;
import com.naturalist.exception.PrimaryKeyConstraintException;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Handling;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.persistence.RdbmsExceptions;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@DomainService
class AccountEntityRepositoryRdbms
        extends AbstractEntityRepository<AccountName, Account>
        implements AccountRepository.AccountEntityRepository {

    private final AccountMapper mapper;

    AccountEntityRepositoryRdbms(AccountMapper mapper) {
        this.mapper = Objects.requireNonNull(mapper, "mapper");
    }

    @Override
    protected Optional<Account> doGetByName(AccountName name) {
        AccountDbo dbo = mapper.selectByName(NamedValues.value(name));
        return Optional.ofNullable(dbo).map(AccountDbo::toEntity);
    }

    @Override
    protected List<Account> doGetByNameSet(Set<AccountName> nameSet) {
        if (nameSet.isEmpty()) return List.of();
        List<String> slugs = nameSet.stream().map(AccountName::value).toList();
        return mapper.selectByNameSet(slugs).stream().map(AccountDbo::toEntity).toList();
    }

    @Override
    protected Page<Account> doGetPage(PageRequest request) {
        int pageSize = request.pageSize();
        List<AccountDbo> rows = mapper.selectPage(pageSize + 1, request.offset());
        boolean immediateMore = rows.size() > pageSize;
        List<Account> content = rows.stream().limit(pageSize).map(AccountDbo::toEntity).toList();

        int pagesAheadKnown = 0;
        boolean moreBeyondLookahead = immediateMore;
        if (request.lookahead() > 0 && immediateMore) {
            int window = request.lookahead() * pageSize + 1;
            int beyond = mapper.countInWindow(request.offset() + pageSize, window);
            pagesAheadKnown = Math.min(request.lookahead(), (beyond + pageSize - 1) / pageSize);
            moreBeyondLookahead = beyond > request.lookahead() * pageSize;
        } else if (request.lookahead() > 0) {
            moreBeyondLookahead = false;
        }
        return new Page<>(content, request.pageNumber(), pageSize, pagesAheadKnown, moreBeyondLookahead);
    }

    @Override
    protected void doInsert(Account entity) {
        MethodObserver methodObserver = observer().forMethod("doInsert");
        AccountDbo dbo = AccountDbo.from(entity);   // from(...) refuses an invalid account
        try {
            mapper.insert(dbo);
        } catch (RuntimeException e) {
            if (RdbmsExceptions.isUniqueViolation(e)) {
                methodObserver.noticeError("sqlInsert", e, Handling.WRAPPED);
                throw new PrimaryKeyConstraintException(entity);
            }
            methodObserver.noticeError("sqlInsert", e, Handling.RETHROWN);
            throw e;
        }
    }

    @Override
    protected void doUpdate(Account entity) {
        AccountDbo dbo = AccountDbo.from(entity);   // from(...) refuses an invalid account
        Integer updated = mapper.updateByName(dbo);
        InvariantObservation rowUpdated = observer()
                .state("doUpdate", i -> i.atLeast(updated, 1, "rowUpdated"))
                .observe(Level.WARN);
        if (!rowUpdated.violations().isEmpty()) {
            throw new EntityNotFoundException(entity);
        }
    }

    @Override
    protected Account doSave(Account entity) {
        if (mapper.selectByName(NamedValues.value(entity.name())) != null) {
            doUpdate(entity);
        } else {
            doInsert(entity);
        }
        return entity;
    }

    @Override
    public Optional<Account> getByEmail(String email) {
        observer().arguments("getByEmail", i -> i.email(email, "email"))
                .throwWhenInvalid();
        return Optional.ofNullable(mapper.selectByEmail(email)).map(AccountDbo::toEntity);
    }

    @Override
    public Page<Account> getLapsedRegistrations(Instant now, PageRequest pageRequest) {
        observer().arguments("getLapsedRegistrations", i -> i
                .notNull(now, "now")
                .valueObject(pageRequest, "pageRequest"))
                .throwWhenInvalid();
        int pageSize = pageRequest.pageSize();
        List<AccountDbo> rows = mapper.selectLapsedPage(now, pageSize + 1, pageRequest.offset());
        boolean immediateMore = rows.size() > pageSize;
        List<Account> content = rows.stream().limit(pageSize).map(AccountDbo::toEntity).toList();

        int pagesAheadKnown = 0;
        boolean moreBeyondLookahead = immediateMore;
        if (pageRequest.lookahead() > 0 && immediateMore) {
            int window = pageRequest.lookahead() * pageSize + 1;
            int beyond = mapper.countLapsedInWindow(now, pageRequest.offset() + pageSize, window);
            pagesAheadKnown = Math.min(pageRequest.lookahead(), (beyond + pageSize - 1) / pageSize);
            moreBeyondLookahead = beyond > pageRequest.lookahead() * pageSize;
        } else if (pageRequest.lookahead() > 0) {
            moreBeyondLookahead = false;
        }
        return new Page<>(content, pageRequest.pageNumber(), pageSize, pagesAheadKnown, moreBeyondLookahead);
    }

    @Override
    public Set<AccountName> deleteUnverified(Set<AccountName> names) {
        observer().arguments("deleteUnverified", i -> i.entityNameCollection(names, "names")).throwWhenInvalid();
        if (names.isEmpty()) return Set.of();
        List<String> slugs = names.stream().map(AccountName::value).toList();
        return mapper.deleteUnverified(slugs).stream()
                .map(AccountName::of)
                .collect(Collectors.toUnmodifiableSet());
    }
}
