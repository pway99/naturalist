package com.naturalist.data;

import com.naturalist.ddd.Named;

import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.Objects;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * In-memory repository adapter base for a {@link Named} entity. Delegates every hook
 * to the domain's {@link TestEntitySource} resolved from the shared
 * {@link NaturalistDatabase}. Inherits validation and the observer from
 * {@link AbstractEntityRepository}.
 *
 * @param <NAME>   the entity's name type
 * @param <ENTITY> the named entity type
 * @param <NTS>    the concrete {@link TestEntitySource} type backing this repository
 */
public abstract class AbstractTestEntityRepository<
        NAME,
        ENTITY extends Named<NAME>,
        NTS extends TestEntitySource<NAME, ENTITY>>
        extends AbstractEntityRepository<NAME, ENTITY> {

    final NaturalistDatabase naturalistDatabase;
    final Class<NTS> nts;

    protected AbstractTestEntityRepository(NaturalistDatabase naturalistDatabase) {
        this.naturalistDatabase = Objects.requireNonNull(naturalistDatabase, "naturalistDatabase");
        this.nts = ntsClass();
    }

    protected TestEntitySource<NAME, ENTITY> testEntitySource() {
        return naturalistDatabase.getNamed(nts);
    }

    @Override
    protected Optional<ENTITY> doGetByName(NAME name) {
        return testEntitySource().getByName(name);
    }

    @Override
    protected void doInsert(ENTITY entity) {
        testEntitySource().insert(entity);
    }

    @Override
    protected void doUpdate(ENTITY entity) {
        testEntitySource().update(entity);
    }

    @Override
    protected ENTITY doSave(ENTITY entity) {
        return testEntitySource().save(entity);
    }

    @Override
    protected List<ENTITY> doGetByNameSet(Set<NAME> nameSet) {
        return testEntitySource().entityStream()
                .filter(e -> nameSet.contains(e.key()))
                .toList();
    }

    @Override
    protected Page<ENTITY> doGetPage(PageRequest pageRequest) {
        return testEntitySource().pageOf(pageRequest);
    }

    /**
     * Walks the class hierarchy starting at the runtime type to find the point where
     * {@code AbstractTestEntityRepository}'s type parameters were bound, then reads off
     * the {@code NTS} argument. A direct subclass (the usual case: a mock extending this
     * class with concrete type arguments) resolves on the first iteration. An additional
     * plain subclass with no type parameters of its own — e.g. a production-named
     * {@code <Entity>RepositoryRdms} extending an {@code <Entity>RepositoryMock} — does
     * not itself carry a {@link ParameterizedType} generic superclass, so the walk
     * continues up to the mock that does.
     */
    @SuppressWarnings("unchecked")
    Class<NTS> ntsClass() {
        for (Class<?> current = getClass(); current != null; current = current.getSuperclass()) {
            Type genericSuperclass = current.getGenericSuperclass();
            if (genericSuperclass instanceof ParameterizedType parameterized
                    && parameterized.getRawType() == AbstractTestEntityRepository.class) {
                return (Class<NTS>) parameterized.getActualTypeArguments()[2];
            }
        }
        throw new IllegalStateException(
                "Could not resolve TestEntitySource type argument for " + getClass());
    }
}
