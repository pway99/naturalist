package com.naturalist.naturalist;

import com.naturalist.account.AccountName;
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

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

@DomainService
class NaturalistEntityRepositoryRdbms
        extends AbstractEntityRepository<NaturalistName, Naturalist>
        implements NaturalistRepository.NaturalistEntityRepository {

    private final NaturalistMapper mapper;

    NaturalistEntityRepositoryRdbms(NaturalistMapper mapper) {
        this.mapper = Objects.requireNonNull(mapper, "mapper");
    }

    @Override
    protected Optional<Naturalist> doGetByName(NaturalistName name) {
        NaturalistDbo dbo = mapper.selectByName(NamedValues.value(name));
        return Optional.ofNullable(dbo).map(NaturalistDbo::toEntity);
    }

    @Override
    protected List<Naturalist> doGetByNameSet(Set<NaturalistName> nameSet) {
        if (nameSet.isEmpty()) return List.of();
        List<String> slugs = nameSet.stream().map(NaturalistName::value).toList();
        return mapper.selectByNameSet(slugs).stream().map(NaturalistDbo::toEntity).toList();
    }

    @Override
    protected Page<Naturalist> doGetPage(PageRequest request) {
        int pageSize = request.pageSize();
        List<NaturalistDbo> rows = mapper.selectPage(pageSize + 1, request.offset());
        boolean immediateMore = rows.size() > pageSize;
        List<Naturalist> content = rows.stream().limit(pageSize).map(NaturalistDbo::toEntity).toList();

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
    protected void doInsert(Naturalist entity) {
        MethodObserver methodObserver = observer().forMethod("doInsert");
        NaturalistDbo dbo = NaturalistDbo.from(entity);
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
    protected void doUpdate(Naturalist entity) {
        MethodObserver methodObserver = observer().forMethod("doUpdate");
        NaturalistDbo dbo = NaturalistDbo.from(entity);
        int updated;
        try {
            updated = mapper.updateByName(dbo);
        } catch (RuntimeException e) {
            if (RdbmsExceptions.isUniqueViolation(e)) {
                methodObserver.noticeError("sqlUpdate", e, Handling.WRAPPED);
                throw new PrimaryKeyConstraintException(entity);
            }
            methodObserver.noticeError("sqlUpdate", e, Handling.RETHROWN);
            throw e;
        }
        InvariantObservation rowUpdated = methodObserver
                .state(i -> i.atLeast(updated, 1, "rowUpdated"))
                .observe(Level.WARN);
        if (!rowUpdated.violations().isEmpty()) throw new EntityNotFoundException(entity);
    }

    @Override
    protected Naturalist doSave(Naturalist entity) {
        if (mapper.selectByName(NamedValues.value(entity.name())) != null) {
            doUpdate(entity);
        } else {
            doInsert(entity);
        }
        return entity;
    }

    @Override
    public Optional<Naturalist> getByAccount(AccountName account) {
        observer().arguments("getByAccount", i -> i.entityName(account, "account"))
                .throwWhenInvalid();
        return Optional.ofNullable(mapper.selectByAccount(NamedValues.value(account))).map(NaturalistDbo::toEntity);
    }

    @Override
    public int deleteByAccounts(Set<AccountName> accounts) {
        observer().arguments("deleteByAccounts", i -> i.entityNameCollection(accounts, "accounts"))
                .throwWhenInvalid();
        if (accounts.isEmpty()) return 0;
        return mapper.deleteByAccounts(accounts.stream().map(AccountName::value).toList());
    }
}
