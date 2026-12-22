package com.naturalist.data;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.type.CollectionType;
import com.naturalist.ddd.Named;
import com.naturalist.exception.EntityNotFoundException;
import com.naturalist.exception.ForeignKeyConstraintException;
import com.naturalist.exception.PrimaryKeyConstraintException;
import com.naturalist.exception.UniqueConstraintException;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.test.query.nofanout.SelectTrace;
import org.apache.commons.collections4.MapUtils;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.ParameterizedType;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Objects;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * In-memory data source for a domain entity, keyed on the entity's {@code key()}
 * (the shared {@link Named} port): an {@code EntityName} slug for a {@code NamedEntity},
 * or a UUIDv7 {@code EntityId} for an {@code Entity}. No numeric surrogate id is generated
 * or tracked — {@code PersistenceId} does not exist in Java (ADR-022, superseding ADR-021).
 *
 * <p>Insertion is key-keyed; the primary-key collision check is a {@code key()} collision
 * check. Any {@link UniqueConstraint}s declared by the subclass are enforced alongside it,
 * as are the intra-domain {@link ForeignKeyConstraint}s declared in
 * {@link #foreignKeyConstraints()}.
 *
 * <p>Every subclass receives the surrounding {@link NaturalistDatabase} via its constructor
 * so that intra-domain referential-integrity checks can resolve foreign
 * {@code TestEntitySource} peers through {@link NaturalistDatabase#getNamed}. The reference
 * is held even for sources that declare no foreign-key constraints — the wiring is uniform.
 *
 * <p>Every read and write holds the lock of that {@link NaturalistDatabase}, and a stream runs over a copy of
 * the rows, so a test may read while a background worker writes.
 *
 * @param <NAME>   the entity's key type ({@code EntityName} or {@code EntityId} subtype)
 * @param <ENTITY> the entity type
 */
public abstract class TestEntitySource<NAME, ENTITY extends Named<NAME>> {

    /**
     * Whether {@code insert}/{@code update} flush state back to the source-tree
     * JSON file the entity came from. Read once at class load. Tests do not
     * set the system property → field is {@code false} for the test JVM's
     * lifetime, no {@code @BeforeEach} or runtime {@code System.setProperty}
     * can flip it. Production startup ({@code ConsoleApplication.main}) sets
     * the property before {@code SpringApplication.run}, so this field is
     * already {@code true} when the first {@code TestEntitySource} subclass
     * loads.
     */
    private static final boolean PERSISTENCE_ENABLED =
            Boolean.getBoolean("naturalist.persistence.enabled");

    private static final Observer observer = Observer.forClass(TestEntitySource.class);
    private final Map<NAME, ENTITY> entityMap = new HashMap<>();
    private final Map<NAME, String> originFile = new HashMap<>();
    private @Nullable String defaultInsertFile;
    protected final NaturalistDatabase database;
    private int reads;

    protected TestEntitySource(NaturalistDatabase database) {
        this.database = Objects.requireNonNull(database, "database");
    }

    protected List<UniqueConstraint<ENTITY>> uniqueConstraints() {
        return List.of();
    }

    /**
     * The intra-domain foreign keys an insert, update or load must satisfy, and a delete must not break. A
     * constraint may name this source's own class (a tree, such as a taxon's parent): it then resolves against
     * this source, a loaded file is checked once all its rows are in, and a delete may remove a parent together
     * with its children.
     */
    protected List<ForeignKeyConstraint<ENTITY, ?>> foreignKeyConstraints() {
        return List.of();
    }

    /**
     * How many reads this source has served in the current test: {@code entityStream}, {@code getByName},
     * {@code getByEntityNameSet} and a first {@code pageOf} page each count one. A test proves that a path
     * never consults the data, a role gate say, by asserting it stays zero, without a stub of the query.
     */
    public int reads() {
        synchronized (database) {
            return reads;
        }
    }

    /** One read: counted here and handed to the N+1 select gate. */
    private void read() {
        reads++;
        SelectTrace.record(getClass());
    }

    public Stream<ENTITY> entityStream() {
        synchronized (database) {
            read();
            return List.copyOf(entityMap.values()).stream();
        }
    }

    public Optional<ENTITY> getByName(NAME name) {
        synchronized (database) {
            read();
            return Optional.ofNullable(entityMap.get(name));
        }
    }

    public List<ENTITY> getByEntityNameSet(Set<NAME> nameSet) {
        synchronized (database) {
            read();
            return entityMap.values().stream()
                    .filter(e -> nameSet.contains(e.key()))
                    .toList();
        }
    }

    /**
     * Read a page of entities ordered ascending by {@code name().toString()}. The
     * in-memory adapter sorts on read — the entity map is a {@link HashMap} whose
     * iteration order is unstable, so a deterministic comparator is applied per
     * call. Cost is negligible at fixture scale; a production rdbms adapter would
     * delegate the ordering to {@code ORDER BY} on an indexed column.
     *
     * <p>Lookahead is honoured directly off the sorted list: when
     * {@link PageRequest#lookahead()} is positive, {@code pagesAheadKnown} is the
     * ceiling division of the remaining-row count by {@code pageSize}, capped at
     * {@code lookahead}; {@code moreBeyondLookahead} is set when at least one row
     * exists past the lookahead window. When lookahead is zero, only the cheap
     * "more exists?" signal is populated. The contract observed here matches what
     * the rdbms adapter must produce via its {@code LIMIT pageSize+1} page query
     * plus optional thin probe (see {@code docs/plans/paged-queries-plan.md}
     * Section 2).
     */
    public Page<ENTITY> pageOf(PageRequest pageRequest) {
        List<ENTITY> sorted;
        synchronized (database) {
            if (pageRequest.pageNumber() == 0) { // later pages continue one read
                read();
            }
            sorted = entityMap.values().stream()
                    .sorted(Comparator.comparing(e -> e.key().toString()))
                    .toList();
        }
        int total = sorted.size();
        int offset = pageRequest.offset();
        int pageSize = pageRequest.pageSize();
        int lookahead = pageRequest.lookahead();

        if (offset >= total) {
            return new Page<>(List.of(), pageRequest.pageNumber(), pageSize, 0, false);
        }
        int end = Math.min(offset + pageSize, total);
        List<ENTITY> content = sorted.subList(offset, end);
        int remaining = total - end;

        int pagesAheadKnown;
        boolean moreBeyondLookahead;
        if (lookahead == 0) {
            pagesAheadKnown = 0;
            moreBeyondLookahead = remaining > 0;
        } else {
            int pagesNeededForRemaining = (remaining + pageSize - 1) / pageSize;
            pagesAheadKnown = Math.min(pagesNeededForRemaining, lookahead);
            moreBeyondLookahead = remaining > lookahead * pageSize;
        }
        return new Page<>(content, pageRequest.pageNumber(), pageSize, pagesAheadKnown, moreBeyondLookahead);
    }

    void preSaveChecks(ENTITY entity, NAME excludeName) {
        checksBesideSelfReferences(entity, excludeName);
        checkSelfReferences(entity);
    }

    /**
     * The unique checks and the foreign keys into other sources. The foreign keys into this source itself are
     * {@link #checkSelfReferences}, which {@link #loadFile(String, Function)} runs once the whole file is in,
     * since a file need not list a parent before its children.
     */
    private void checksBesideSelfReferences(ENTITY entity, @Nullable NAME excludeName) {
        for (UniqueConstraint<ENTITY> uniqueConstraint : uniqueConstraints()) {
            Object entityValue = uniqueConstraint.value(entity);
            if (entityValue != null && entityMap.values().stream()
                    .filter(e -> excludeName == null || !e.key().equals(excludeName))
                    .map(uniqueConstraint.valueFunction())
                    .anyMatch(entityValue::equals)) {
                throw new UniqueConstraintException(entity, uniqueConstraint.name(), entityValue);
            }
        }
        for (ForeignKeyConstraint<ENTITY, ?> foreignKeyConstraint : foreignKeyConstraints()) {
            if (!isSelfReference(foreignKeyConstraint)) {
                checkForeignKey(foreignKeyConstraint, entity);
            }
        }
    }

    private void checkSelfReferences(ENTITY entity) {
        for (ForeignKeyConstraint<ENTITY, ?> foreignKeyConstraint : foreignKeyConstraints()) {
            if (isSelfReference(foreignKeyConstraint)) {
                checkForeignKey(foreignKeyConstraint, entity);
            }
        }
    }

    private <FK_NAME> void checkForeignKey(ForeignKeyConstraint<ENTITY, FK_NAME> fk, ENTITY entity) {
        FK_NAME foreignValue = fk.value(entity);
        if (foreignValue == null) {
            return;
        }
        if (isSelfReference(fk)) {
            // A tree (a taxon's parent is a taxon) refers to this source. Asking the database for it
            // would build it again while it is still loading, and recurse.
            if (!entityMap.containsKey(foreignValue)) {
                throw new ForeignKeyConstraintException(entity, fk.name(), foreignValue);
            }
            return;
        }
        TestEntitySource<FK_NAME, ?> foreignSource = database.getNamed(fk.foreignSourceClass());
        if (foreignSource.getByName(foreignValue).isEmpty()) {
            throw new ForeignKeyConstraintException(entity, fk.name(), foreignValue);
        }
    }

    private boolean isSelfReference(ForeignKeyConstraint<ENTITY, ?> fk) {
        return fk.foreignSourceClass().equals(getClass());
    }

    public void insert(ENTITY entity) {
        synchronized (database) {
            SelectTrace.recordWrite();
            requireNew(observer.forMethod("insert"), entity);
            preSaveChecks(entity, null);
            NAME name = entity.key();
            entityMap.put(name, entity);
            if (!originFile.containsKey(name)) {
                originFile.put(name, defaultInsertFile);
            }
            flushIfWritable();
        }
    }

    /** Refuses a null or invalid {@code entity}, or one whose key is taken, observing under the caller's method. */
    private void requireNew(MethodObserver methodObserver, ENTITY entity) {
        final ENTITY argument = entity;
        methodObserver.arguments(i -> i.namedEntity(argument, "entity")).throwWhenInvalid();
        if (entityMap.containsKey(entity.key())) {
            throw new PrimaryKeyConstraintException(entity);
        }
    }

    public void update(ENTITY entity) {
        synchronized (database) {
            SelectTrace.recordWrite();
            observer.arguments("update", i -> i.namedEntity(entity, "entity")).throwWhenInvalid();
            NAME name = entity.key();
            if (name == null || !entityMap.containsKey(name)) {
                throw new EntityNotFoundException(entity);
            }
            preSaveChecks(entity, name);
            entityMap.replace(name, entity);
            flushIfWritable();
        }
    }

    /**
     * Removes every stored entity keyed by one of {@code names}, returning how many were removed
     * (an unknown name removes nothing). Inbound foreign keys are enforced the way Postgres enforces
     * them: if any source already registered in this {@link NaturalistDatabase} declares a
     * {@link ForeignKeyConstraint} into this source and still holds a row referencing one of
     * {@code names}, nothing is removed and {@link ForeignKeyConstraintException} is thrown. A caller
     * deletes children before their parent, as it must against the rdbms adapter. Sources load
     * lazily, so only children already registered are checked: a repository that deletes a
     * parent acquires its child sources first.
     */
    public int delete(Set<NAME> names) {
        synchronized (database) {
            SelectTrace.recordWrite();
            MethodObserver methodObserver = observer.forMethod("delete");
            methodObserver.arguments(i -> i.notNull(names, "names")).throwWhenInvalid();
            @Nullable ForeignKeyConstraintException referenced = null;
            for (Object registered : database.sourceMap.values()) {
                if (referenced == null) {
                    referenced = inboundReference((TestEntitySource<?, ?>) registered, names);
                }
            }
            final boolean unreferenced = referenced == null;
            methodObserver.state(i -> i.isTrue(unreferenced, "noInboundReference")).observe(Level.WARN);
            if (referenced != null) {
                throw referenced;
            }
            Set<String> touchedFiles = names.stream()
                    .filter(entityMap::containsKey)
                    .map(originFile::get)
                    .filter(file -> file != null)
                    .collect(Collectors.toSet());
            int removed = 0;
            for (NAME name : names) {
                if (entityMap.remove(name) != null) {
                    originFile.remove(name);
                    removed++;
                }
            }
            flushIfWritable(touchedFiles);
            return removed;
        }
    }

    /** The refusal for the first row of {@code child} referencing one of {@code names}, or {@code null} if none does. */
    private <CHILD extends Named<?>> @Nullable ForeignKeyConstraintException inboundReference(
            TestEntitySource<?, CHILD> child, Set<NAME> names) {
        for (ForeignKeyConstraint<CHILD, ?> fk : child.foreignKeyConstraints()) {
            if (!fk.foreignSourceClass().equals(getClass())) {
                continue;
            }
            for (CHILD row : child.entityMap.values()) {
                if (child == this && names.contains(row.key())) {
                    continue; // in a tree, a child deleted together with its parent does not keep the parent
                }
                Object foreignValue = fk.value(row);
                if (foreignValue != null && names.contains(foreignValue)) {
                    return new ForeignKeyConstraintException(row, fk.name(), foreignValue);
                }
            }
        }
        return null;
    }

    /**
     * Insert-or-update, resolved by identity rather than by attempting
     * {@link #insert} or {@link #update} and catching the other's constraint
     * exception to recover. Three cases, evaluated in order:
     * <ol>
     *   <li>An entity keyed by {@code entity.key()} already exists — updated in
     *       place, exactly like {@link #update}.</li>
     *   <li>No match on {@code entity.key()}, but {@code entity} collides with an
     *       existing row on one of {@link #uniqueConstraints()} — that existing
     *       row is updated with {@code entity}'s other field values via
     *       {@link #withKey}. <b>The existing row's key is retained;
     *       {@code entity}'s own key is discarded.</b> A caller that mints a
     *       fresh surrogate key on every call (e.g. a fresh {@code EntityId} per
     *       attempt, as {@code CitationAssociation} attribution does) still
     *       converges on exactly one persisted row: the unique-constrained value
     *       is the entity's real identity for dedup purposes, the caller-supplied
     *       key is not. This branch requires the concrete source to override
     *       {@link #withKey} — the default throws {@link UnsupportedOperationException},
     *       so a source that hasn't opted in fails loudly here rather than being
     *       silently unreachable or (worse) reflectively guessed at.</li>
     *   <li>Neither matches — inserted as new via {@link #insert}, which also
     *       handles origin-file tracking and the flush for that case.</li>
     * </ol>
     * Origin-file tracking is unaffected by case 2: the reconciled entity's
     * {@code key()} equals the retained (existing) key, so {@link #flushIfWritable}
     * resolves the same {@code originFile} entry the row already had — no new
     * tracking needed, and the row keeps flushing to the file it was loaded from.
     *
     * <p><b>Returns the entity actually persisted</b> — {@code entity} itself in
     * cases 1 and 3, but the {@link #withKey}-reconciled value in case 2. A
     * caller that already built a dependent record referencing {@code entity}'s
     * own key (e.g. an assignment record referencing this entity's id) before
     * calling {@code save} must rebuild that reference from the returned value
     * once case 2 fires, or it ends up pointing at a key that was never actually
     * written — this method does not and cannot know about such dependents, so
     * it is the caller's responsibility.
     */
    public ENTITY save(ENTITY entity) {
        synchronized (database) {
            SelectTrace.recordWrite();
            final ENTITY argument = entity;
            observer.arguments("save", i -> i.namedEntity(argument, "entity")).throwWhenInvalid();

            NAME name = entity.key();
            if (name != null && entityMap.containsKey(name)) {
                preSaveChecks(entity, name);
                entityMap.replace(name, entity);
                flushIfWritable();
                return entity;
            }

            NAME matchedKey = findUniqueConstraintMatch(entity);
            if (matchedKey != null) {
                ENTITY reconciled = matchedKey.equals(entity.key()) ? entity : withKey(entity, matchedKey);
                preSaveChecks(reconciled, matchedKey);
                entityMap.replace(matchedKey, reconciled);
                flushIfWritable();
                return reconciled;
            }

            insert(entity);
            return entity;
        }
    }

    /**
     * The key of a stored entity whose value for some declared
     * {@link UniqueConstraint} equals {@code entity}'s value for that same
     * constraint, or {@code null} if none matches (or {@code entity} declares no
     * unique constraints). Mirrors the null-value-skips-the-check convention
     * {@link #preSaveChecks} uses.
     */
    private @Nullable NAME findUniqueConstraintMatch(ENTITY entity) {
        for (UniqueConstraint<ENTITY> uniqueConstraint : uniqueConstraints()) {
            Object entityValue = uniqueConstraint.value(entity);
            if (entityValue == null) {
                continue;
            }
            for (Map.Entry<NAME, ENTITY> stored : entityMap.entrySet()) {
                if (entityValue.equals(uniqueConstraint.valueFunction().apply(stored.getValue()))) {
                    return stored.getKey();
                }
            }
        }
        return null;
    }

    /**
     * Rebuilds {@code entity} carrying {@code key} instead of its own, for the
     * unique-constraint branch of {@link #save}. Default throws: a source only
     * participates in constraint-matched save when it declares how to do so —
     * there is no generic way to substitute one component of an arbitrary
     * record without either a per-type hook (this) or reflection over the
     * canonical constructor. Reflection was tried and rejected: it would guess
     * the identity component by the {@code NamedEntity}/{@code Entity} naming
     * convention (nothing enforces that guess) and silently re-run the record's
     * compact constructor on reconstruction, which is not guaranteed idempotent
     * in general even where it happens to be today.
     */
    protected ENTITY withKey(ENTITY entity, NAME key) {
        throw new UnsupportedOperationException(
                getClass().getSimpleName() + " does not support save() by unique constraint; "
                        + "override withKey(...) to enable it.");
    }

    boolean isEmpty() {
        return MapUtils.isEmpty(entityMap);
    }

    public void loadFiles(String pathFormat, String... replacements) {
        Stream.of(replacements)
                .map(pathFormat::formatted)
                .forEach(this::loadFile);
    }

    /**
     * The Jackson mapper this source uses to read and write its catalog. Defaults to the
     * shared base mapper. A source whose entity has a component needing per-domain
     * (de)serialization — e.g. an {@code OrganismObservation} subject — overrides this to
     * register the domain's codec.
     */
    protected ObjectMapper mapper() {
        return TestDataHelper.mapper;
    }

    public void loadFile(String relativePath) {
        loadFile(relativePath, json -> {
            try {
                return mapper().readerForListOf(entityClass()).readValue(json);
            } catch (JsonProcessingException e) {
                throw new java.io.UncheckedIOException(e);
            }
        });
    }

    /**
     * Loads a catalog file whose on-disk shape is not the entity's own Jackson
     * shape — the parser turns the file's text into entities. Origin tracking and
     * {@code defaultInsertFile} registration behave exactly as for
     * {@link #loadFile(String)}, so entities inserted later (e.g. by a console
     * write) flush back to this file rather than being silently dropped.
     *
     * <p>A source using this overload MUST also override {@link #writable} and
     * {@link #writableClass()} so the flush writes the same shape the parser
     * reads. Overriding one without the other produces a file the loader cannot
     * read back on the next boot.
     */
    protected void loadFile(String relativePath, Function<String, List<ENTITY>> parser) {
        if (defaultInsertFile == null) {
            defaultInsertFile = relativePath;
        }
        String json = TestDataHelper.readFileToString(relativePath);
        MethodObserver methodObserver = observer.forMethod("loadFile");
        List<ENTITY> loaded = parser.apply(json);
        for (ENTITY entity : loaded) {
            requireNew(methodObserver, entity);
            checksBesideSelfReferences(entity, null);
            entityMap.put(entity.key(), entity);
            originFile.put(entity.key(), relativePath);
        }
        for (ENTITY entity : loaded) {
            checkSelfReferences(entity);
        }
    }

    /**
     * The on-disk form of a single entity. Defaults to the entity itself.
     * Override together with {@link #writableClass()} when the catalog file's
     * shape differs from the entity's Jackson shape — for instance when a
     * component is an open interface or abstract type Jackson cannot
     * round-trip.
     */
    protected Object writable(ENTITY entity) {
        return entity;
    }

    /** The declared type {@link #writable} returns. */
    protected Class<?> writableClass() {
        return entityClass();
    }

    /**
     * Group entities by the file they came from and rewrite each file in place. Only
     * fires when persistence is enabled (production composition root). Per-flush:
     * entries with no resolvable source-tree path (e.g. running outside a Maven
     * layout) are skipped silently — the heuristic matches the project's dev-tool
     * framing rather than failing.
     */
    private void flushIfWritable() {
        flushIfWritable(Set.of());
    }

    /**
     * As {@link #flushIfWritable()}, and also rewrites each of {@code alsoWrite} even when no entity
     * is left in it — a delete that empties a file must still empty it on disk.
     */
    private void flushIfWritable(Set<String> alsoWrite) {
        if (!PERSISTENCE_ENABLED) return;
        // Sort by name().toString() to match pageOf's read-side ordering. The entity
        // map is a HashMap, so iteration order is unstable; without a sort, every flush
        // reshuffles file contents and produces noisy diffs.
        Map<String, List<ENTITY>> byFile = entityMap.values().stream()
                .filter(e -> originFile.get(e.key()) != null)
                .sorted(Comparator.comparing(e -> e.key().toString()))
                .collect(Collectors.groupingBy(e -> originFile.get(e.key())));
        for (String emptied : alsoWrite) {
            byFile.putIfAbsent(emptied, List.of());
        }
        for (Map.Entry<String, List<ENTITY>> entry : byFile.entrySet()) {
            Path target = resolveSourcePath(entry.getKey());
            if (target == null) continue;
            writeJsonAtomic(target, entry.getValue());
        }
    }

    private @Nullable Path resolveSourcePath(String relativePath) {
        URL classpathUrl = getClass().getResource("/" + relativePath);
        if (classpathUrl == null) return null;
        try {
            String filePath = Paths.get(classpathUrl.toURI()).toString();
            if (!filePath.contains("/target/classes/")) return null;
            return Paths.get(filePath.replace("/target/classes/", "/src/main/resources/"));
        } catch (URISyntaxException e) {
            // test support throws on a bad setup so whoever runs it sees it at once
            throw new IllegalStateException("cannot resolve the source path of " + relativePath, e);
        }
    }

    private void writeJsonAtomic(Path target, List<ENTITY> entities) {
        try {
            CollectionType listType = mapper().getTypeFactory()
                    .constructCollectionType(List.class, writableClass());
            List<Object> writables = entities.stream()
                    .map(this::writable)
                    .collect(Collectors.toList());
            byte[] bytes = mapper().writerFor(listType)
                    .withDefaultPrettyPrinter()
                    .writeValueAsBytes(writables);
            Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
            Files.write(tmp, bytes);
            Files.move(tmp, target,
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @SuppressWarnings("unchecked")
    Class<ENTITY> entityClass() {
        return (Class<ENTITY>) ((ParameterizedType) getClass().getGenericSuperclass()).getActualTypeArguments()[1];
    }
}
