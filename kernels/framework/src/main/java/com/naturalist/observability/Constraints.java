package com.naturalist.observability;

import com.naturalist.ddd.Aggregate;
import com.naturalist.ddd.BehavioralCollection;
import com.naturalist.ddd.Criteria;
import com.naturalist.ddd.DomainEvent;
import com.naturalist.ddd.EmailAddress;
import com.naturalist.ddd.WebAddress;
import com.naturalist.ddd.Entity;
import com.naturalist.ddd.EntityId;
import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.EntityNameSet;
import com.naturalist.ddd.Named;
import com.naturalist.ddd.NamedValue;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ddd.ReadModel;
import com.naturalist.ddd.Request;
import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.constraints.AggregateOrNullConstraint;
import com.naturalist.observability.constraints.EmailFormatConstraint;
import com.naturalist.observability.constraints.EntityIdConstraints;
import com.naturalist.observability.constraints.EntriesConstraint;
import com.naturalist.observability.constraints.EnumValueConstraint;
import com.naturalist.observability.constraints.EntityNameConstraints;
import com.naturalist.observability.constraints.IdentifierConstraints;
import com.naturalist.observability.constraints.InRangeConstraint;
import com.naturalist.observability.constraints.InRangeOrNullConstraint;
import com.naturalist.observability.constraints.IsFalseConstraint;
import com.naturalist.observability.constraints.IsPresentConstraint;
import com.naturalist.observability.constraints.IsTrueConstraint;
import com.naturalist.observability.constraints.IsTrueOfConstraint;
import com.naturalist.observability.constraints.KebabFormatConstraint;
import com.naturalist.observability.constraints.NamedEntityOrNullConstraint;
import com.naturalist.observability.constraints.NamedValueConstraints;
import com.naturalist.observability.constraints.NoNullElementsConstraint;
import com.naturalist.observability.constraints.NotBlankConstraint;
import com.naturalist.observability.constraints.NotEmptyConstraint;
import com.naturalist.observability.constraints.NotNullConstraint;
import com.naturalist.observability.constraints.ObservableCollectionConstraint;
import com.naturalist.observability.constraints.ObservableConstraint;
import com.naturalist.observability.constraints.ObservableOrNullConstraint;
import com.naturalist.observability.constraints.StringLengthLessThanConstraint;
import com.naturalist.observability.constraints.ValueObjectCollectionConstraint;
import com.naturalist.observability.constraints.ValueObjectOrNullConstraint;
import com.naturalist.observability.constraints.WebAddressFormatConstraint;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.lang.String;


public class Constraints {

    final List<Constraint<?>> constraints = new ArrayList<>();
    private boolean skippedBlock;

    public <E extends Named<?>> Constraints namedEntity(E entity, String name) {
        return namedEntity(entity, Function.identity(), name);
    }

    public <O, E extends Named<?>> Constraints namedEntity(O o, Function<O, E> valueFunction, String name) {
        return add(new ObservableConstraint<>(o, valueFunction, name));
    }

    /** {@link #namedEntity} by the rules the caller needs and no other: see {@link Rules}. */
    public <E extends Named<?>> Constraints namedEntity(E entity, String name, Rules<E> rules) {
        return add(new ObservableConstraint<>(entity, Function.identity(), name, rules));
    }

    /**
     * Null-tolerant variant of {@link #namedEntity}. A null reference passes
     * (the field's {@code @Nullable} declaration is respected); a non-null
     * reference is descended into and its own {@code invariants()} are walked
     * by the graph walker. Use for {@code @Nullable NamedEntity} record
     * components — most commonly nullable child entities on an aggregate
     * (e.g. {@code @Nullable EggStage egg} on {@code InsectFamilyInfo}).
     */
    public <E extends Named<?>> Constraints namedEntityOrNull(E entity, String name) {
        return namedEntityOrNull(entity, Function.identity(), name);
    }

    public <O, E extends Named<?>> Constraints namedEntityOrNull(O o, Function<O, E> valueFunction, String name) {
        return add(new NamedEntityOrNullConstraint<>(o, valueFunction, name));
    }

    /** {@link #namedEntityOrNull} by the rules the caller needs and no other: see {@link Rules}. */
    public <E extends Named<?>> Constraints namedEntityOrNull(E entity, String name, Rules<E> rules) {
        return add(new ObservableOrNullConstraint<>(entity, Function.identity(), name, rules));
    }

    /**
     * Validate a non-null {@link Aggregate} child and descend into its invariants.
     * Type-specific counterpart to {@link #observable} for aggregate children.
     */
    public <A extends Aggregate> Constraints aggregate(A aggregate, String name) {
        return aggregate(aggregate, Function.identity(), name);
    }

    public <O, A extends Aggregate> Constraints aggregate(O o, Function<O, A> valueFunction, String name) {
        return add(new ObservableConstraint<>(o, valueFunction, name));
    }

    /** {@link #aggregate} by the rules the caller needs and no other: see {@link Rules}. */
    public <A extends Aggregate> Constraints aggregate(A aggregate, String name, Rules<A> rules) {
        return add(new ObservableConstraint<>(aggregate, Function.identity(), name, rules));
    }

    /**
     * Null-tolerant variant of {@link #aggregate}. A null reference passes
     * (the field's {@code @Nullable} declaration is respected); a non-null
     * reference is descended into and its own {@code invariants()} are walked
     * by the graph walker. Use for a {@code @Nullable Aggregate} record
     * component — a nullable child aggregate on a parent aggregate.
     */
    public <A extends Aggregate> Constraints aggregateOrNull(A aggregate, String name) {
        return aggregateOrNull(aggregate, Function.identity(), name);
    }

    public <O, A extends Aggregate> Constraints aggregateOrNull(O o, Function<O, A> valueFunction, String name) {
        return add(new AggregateOrNullConstraint<>(o, valueFunction, name));
    }

    /** {@link #aggregateOrNull} by the rules the caller needs and no other: see {@link Rules}. */
    public <A extends Aggregate> Constraints aggregateOrNull(A aggregate, String name, Rules<A> rules) {
        return add(new ObservableOrNullConstraint<>(aggregate, Function.identity(), name, rules));
    }

    /**
     * Validate a non-null {@link ReadModel} child and descend into its invariants.
     * Type-specific counterpart to {@link #observable} for read-model children —
     * assembled projections such as {@code Insect} or the rank views.
     */
    public <R extends ReadModel> Constraints readModel(R readModel, String name) {
        return readModel(readModel, Function.identity(), name);
    }

    public <O, R extends ReadModel> Constraints readModel(O o, Function<O, R> valueFunction, String name) {
        return add(new ObservableConstraint<>(o, valueFunction, name));
    }

    /** {@link #readModel} by the rules the caller needs and no other: see {@link Rules}. */
    public <R extends ReadModel> Constraints readModel(R readModel, String name, Rules<R> rules) {
        return add(new ObservableConstraint<>(readModel, Function.identity(), name, rules));
    }

    /**
     * Null-tolerant variant of {@link #readModel}. A null reference passes; a
     * non-null reference is descended into. Use for a {@code @Nullable ReadModel}
     * component — an optional rank, citations or features on a composed read model.
     */
    public <R extends ReadModel> Constraints readModelOrNull(R readModel, String name) {
        return readModelOrNull(readModel, Function.identity(), name);
    }

    public <O, R extends ReadModel> Constraints readModelOrNull(O o, Function<O, R> valueFunction, String name) {
        return add(new ObservableOrNullConstraint<>(o, valueFunction, name));
    }

    /** {@link #readModelOrNull} by the rules the caller needs and no other: see {@link Rules}. */
    public <R extends ReadModel> Constraints readModelOrNull(R readModel, String name, Rules<R> rules) {
        return add(new ObservableOrNullConstraint<>(readModel, Function.identity(), name, rules));
    }

    /**
     * Validate non-null {@link Criteria} and descend into their invariants: what a lookup is asked with, such as a
     * {@code PageRequest}.
     */
    public <C extends Criteria> Constraints criteria(C criteria, String name) {
        return criteria(criteria, Function.identity(), name);
    }

    public <O, C extends Criteria> Constraints criteria(O o, Function<O, C> valueFunction, String name) {
        return add(new ObservableConstraint<>(o, valueFunction, name));
    }

    /** {@link #criteria} by the rules the caller needs and no other: see {@link Rules}. */
    public <C extends Criteria> Constraints criteria(C criteria, String name, Rules<C> rules) {
        return add(new ObservableConstraint<>(criteria, Function.identity(), name, rules));
    }

    /**
     * Null-tolerant variant of {@link #criteria}: a null reference passes, a non-null one is descended into. Use for a
     * {@code @Nullable Criteria}, such as the cursor of a first page.
     */
    public <C extends Criteria> Constraints criteriaOrNull(C criteria, String name) {
        return criteriaOrNull(criteria, Function.identity(), name);
    }

    public <O, C extends Criteria> Constraints criteriaOrNull(O o, Function<O, C> valueFunction, String name) {
        return add(new ObservableOrNullConstraint<>(o, valueFunction, name));
    }

    /** {@link #criteriaOrNull} by the rules the caller needs and no other: see {@link Rules}. */
    public <C extends Criteria> Constraints criteriaOrNull(C criteria, String name, Rules<C> rules) {
        return add(new ObservableOrNullConstraint<>(criteria, Function.identity(), name, rules));
    }

    /** Validate a non-null {@link Request} and descend into its invariants: what is asked to be done. */
    public <R extends Request> Constraints request(R request, String name) {
        return request(request, Function.identity(), name);
    }

    public <O, R extends Request> Constraints request(O o, Function<O, R> valueFunction, String name) {
        return add(new ObservableConstraint<>(o, valueFunction, name));
    }

    /** {@link #request} by the rules the caller needs and no other: see {@link Rules}. */
    public <R extends Request> Constraints request(R request, String name, Rules<R> rules) {
        return add(new ObservableConstraint<>(request, Function.identity(), name, rules));
    }

    /** Null-tolerant variant of {@link #request}: a null reference passes, a non-null one is descended into. */
    public <R extends Request> Constraints requestOrNull(R request, String name) {
        return requestOrNull(request, Function.identity(), name);
    }

    public <O, R extends Request> Constraints requestOrNull(O o, Function<O, R> valueFunction, String name) {
        return add(new ObservableOrNullConstraint<>(o, valueFunction, name));
    }

    /** {@link #requestOrNull} by the rules the caller needs and no other: see {@link Rules}. */
    public <R extends Request> Constraints requestOrNull(R request, String name, Rules<R> rules) {
        return add(new ObservableOrNullConstraint<>(request, Function.identity(), name, rules));
    }

    /** Validate a non-null {@link DomainEvent} and descend into its invariants: what happened. */
    public <E extends DomainEvent> Constraints domainEvent(E domainEvent, String name) {
        return domainEvent(domainEvent, Function.identity(), name);
    }

    public <O, E extends DomainEvent> Constraints domainEvent(O o, Function<O, E> valueFunction, String name) {
        return add(new ObservableConstraint<>(o, valueFunction, name));
    }

    /** {@link #domainEvent} by the rules the caller needs and no other: see {@link Rules}. */
    public <E extends DomainEvent> Constraints domainEvent(E domainEvent, String name, Rules<E> rules) {
        return add(new ObservableConstraint<>(domainEvent, Function.identity(), name, rules));
    }

    /** Null-tolerant variant of {@link #domainEvent}: a null reference passes, a non-null one is descended into. */
    public <E extends DomainEvent> Constraints domainEventOrNull(E domainEvent, String name) {
        return domainEventOrNull(domainEvent, Function.identity(), name);
    }

    public <O, E extends DomainEvent> Constraints domainEventOrNull(O o, Function<O, E> valueFunction, String name) {
        return add(new ObservableOrNullConstraint<>(o, valueFunction, name));
    }

    /** {@link #domainEventOrNull} by the rules the caller needs and no other: see {@link Rules}. */
    public <E extends DomainEvent> Constraints domainEventOrNull(E domainEvent, String name, Rules<E> rules) {
        return add(new ObservableOrNullConstraint<>(domainEvent, Function.identity(), name, rules));
    }

    public <V extends ValueObject> Constraints valueObject(V valueObject, String name) {
        return valueObject(valueObject, Function.identity(), name);
    }

    public <O, V extends ValueObject> Constraints valueObject(O o, Function<O, V> valueFunction, String name) {
        return add(new ObservableConstraint<>(o, valueFunction, name));
    }

    /** {@link #valueObject} by the rules the caller needs and no other: see {@link Rules}. */
    public <V extends ValueObject> Constraints valueObject(V valueObject, String name, Rules<V> rules) {
        return add(new ObservableConstraint<>(valueObject, Function.identity(), name, rules));
    }

    public <V extends ValueObject> Constraints valueObjectOrNull(V valueObject, String name) {
        return valueObjectOrNull(valueObject, Function.identity(), name);
    }

    public <O, V extends ValueObject> Constraints valueObjectOrNull(O o, Function<O, V> valueFunction, String name) {
        return add(new ValueObjectOrNullConstraint<>(o, valueFunction, name));
    }

    /** {@link #valueObjectOrNull} by the rules the caller needs and no other: see {@link Rules}. */
    public <V extends ValueObject> Constraints valueObjectOrNull(V valueObject, String name, Rules<V> rules) {
        return add(new ObservableOrNullConstraint<>(valueObject, Function.identity(), name, rules));
    }

    /**
     * Validate a non-null {@link Collection} of {@link ValueObject} elements and
     * descend into each element's own {@link ValueObject#invariants()}. Null
     * collection fails; empty collection passes — pair with {@link #notEmpty}
     * when empty is also illegal.
     */
    public <O, V extends ValueObject> Constraints valueObjectCollection(O o, Function<O, Collection<V>> valueFunction, String name) {
        return add(new ValueObjectCollectionConstraint<>(o, valueFunction, name));
    }

    /**
     * Direct-value form of {@link #valueObjectCollection(Object, Function, String)}: a collection a
     * method was given, such as a parameter. Null fails, a null element fails, empty passes; each
     * element's own invariants are descended into under {@code name}, a rule many elements break counted once.
     */
    public <V extends ValueObject> Constraints valueObjectCollection(Collection<V> valueObjects, String name) {
        return valueObjectCollection(valueObjects, Function.identity(), name);
    }

    /**
     * Validate a non-null {@link Collection} of {@link Observable} elements and
     * descend into each element's own {@link Observable#invariants()}. Null
     * collection fails; empty collection passes — pair with {@link #notEmpty}
     * when empty is also illegal. Generalizes {@link #valueObjectCollection} from
     * {@link ValueObject} to any {@link Observable} — use for collections whose
     * element type is not a {@code ValueObject} (e.g. a taxonomy {@code RankName}
     * set, whose {@code invariants()} runtime-dispatches to its backing
     * {@code EntityName}).
     */
    public <O extends Observable> Constraints observableCollection(Collection<? extends O> value, String name) {
        return add(new ObservableCollectionConstraint<>(value, name));
    }

    /**
     * Every key and every value of a map passes its check, each written as for a single value:
     *
     * <pre>{@code
     * .entries(parentPages, "parentPages",
     *         (c, rank) -> c.identifier(rank, "rank"),
     *         (c, page) -> c.namedValue(page, "page"))
     * }</pre>
     *
     * <p>A null map is invalid under {@code name}, so no {@link #notNull} is needed beside it; an empty map is valid. A
     * bad key or value is counted below {@code name} ({@code parentPages.rank}), once however many there are.
     */
    public <K, V> Constraints entries(Map<K, V> map, String name, BiConsumer<Constraints, K> keyCheck,
                                      BiConsumer<Constraints, V> valueCheck) {
        return add(new EntriesConstraint<>(map, name, keyCheck, valueCheck));
    }

    /**
     * Validate a non-null {@link BehavioralCollection} child and descend into its
     * invariants. Type-specific counterpart to {@link #observable} for behavioral
     * collection children — most commonly an {@code ImageCollection} or
     * {@code LifeStageCollection} held by an aggregate.
     */
    public <B extends BehavioralCollection<?>> Constraints behavioralCollection(B collection, String name) {
        return behavioralCollection(collection, Function.identity(), name);
    }

    public <O, B extends BehavioralCollection<?>> Constraints behavioralCollection(O o, Function<O, B> valueFunction, String name) {
        return add(new ObservableConstraint<>(o, valueFunction, name));
    }

    /**
     * Validate any {@link Observable} child and descend into its invariants. Use for
     * Observable members that are neither {@link Entity} nor {@link ValueObject} —
     * most commonly a {@link com.naturalist.ddd.BehavioralCollection} held by an
     * {@link com.naturalist.ddd.Aggregate}.
     */
    public <V extends Observable> Constraints observable(V observable, String name) {
        return observable(observable, Function.identity(), name);
    }

    public <O, V extends Observable> Constraints observable(O o, Function<O, V> valueFunction, String name) {
        return add(new ObservableConstraint<>(o, valueFunction, name));
    }

    /** {@link #observable} by the rules the caller needs and no other: see {@link Rules}. */
    public <V extends Observable> Constraints observable(V observable, String name, Rules<V> rules) {
        return add(new ObservableConstraint<>(observable, Function.identity(), name, rules));
    }

    /** Null-tolerant variant of {@link #observable}: a null reference passes; a non-null one is descended into. */
    public <V extends Observable> Constraints observableOrNull(V observable, String name) {
        return observableOrNull(observable, Function.identity(), name);
    }

    public <O, V extends Observable> Constraints observableOrNull(O o, Function<O, V> valueFunction, String name) {
        return add(new ObservableOrNullConstraint<>(o, valueFunction, name));
    }

    /** {@link #observableOrNull} by the rules the caller needs and no other: see {@link Rules}. */
    public <V extends Observable> Constraints observableOrNull(V observable, String name, Rules<V> rules) {
        return add(new ObservableOrNullConstraint<>(observable, Function.identity(), name, rules));
    }

    public <E extends EntityName> Constraints entityName(E e, String name) {
        return add(new EntityNameConstraints.EntityNameConstraint<>(e, name));
    }

    /**
     * Null-tolerant variant of {@link #entityName}. A null value passes; a
     * non-null value must satisfy {@link EntityName#isValid()} (kebab-case
     * format and subtype {@code maxLength()}). Use for {@code @Nullable
     * EntityName} record components — the reference is optional, but when
     * present it must still be a valid slug.
     */
    public <E extends EntityName> Constraints entityNameOrNull(E e, String name) {
        return add(new EntityNameConstraints.EntityNameOrNullConstraint<>(e, name));
    }

    public <F extends EntityId> Constraints entityId(F f, String name) {
        return add(new EntityIdConstraints.EntityIdConstraint<>(f, name));
    }

    /**
     * Null-tolerant variant of {@link #entityId}. A null value passes; a non-null
     * value must be a valid UUIDv7. Use for a {@code @Nullable EntityId} component.
     */
    public <F extends EntityId> Constraints entityIdOrNull(F f, String name) {
        return add(new EntityIdConstraints.EntityIdOrNullConstraint<>(f, name));
    }

    /**
     * Every element is a valid id. A null collection and a null element are invalid, so no {@link #notNull} is needed
     * beside it; an empty collection is valid.
     */
    public <I extends EntityId> Constraints entityIdCollection(Collection<I> entityIds, String name) {
        return add(new EntityIdConstraints.EntityIdCollectionConstraint<>(entityIds, name));
    }

    /**
     * Polymorphic identifier check — dispatches at runtime to
     * {@link #entityName}- or {@link #entityId}-equivalent validation based on the
     * concrete type of {@code value}. Use at boundaries where the identifier branch
     * is not fixed at compile time (for example, the {@code NAME} generic on
     * {@link com.naturalist.data.AbstractEntityQuery}).
     */
    public <V> Constraints identifier(V value, String name) {
        return add(new IdentifierConstraints.IdentifierConstraint<>(value, name));
    }

    /**
     * Null-tolerant variant of {@link #identifier}. A null value passes; a non-null
     * value is validated by its runtime type.
     */
    public <V> Constraints identifierOrNull(V value, String name) {
        return add(new IdentifierConstraints.IdentifierOrNullConstraint<>(value, name));
    }

    /**
     * Polymorphic identifier-set check — null set is invalid; every element is
     * validated by runtime type (see {@link #identifier}).
     */
    public <V> Constraints identifierSet(Set<V> value, String name) {
        return add(new IdentifierConstraints.IdentifierSetConstraint<>(value, name));
    }

    public <E extends EntityName> Constraints entityNameCollection(Collection<E> entityNames, String name) {
        return add(new EntityNameConstraints.EntityNameCollectionConstraint<>(entityNames, name));
    }

    public <E extends EntityName> Constraints entityNameSet(EntityNameSet<E> set, String name) {
        return add(new EntityNameConstraints.EntityNameSetConstraint<>(set, name));
    }

    public <O, E extends EntityName> Constraints entityNameSet(O o, Function<O, EntityNameSet<E>> valueFunction, String name) {
        return add(new EntityNameConstraints.EntityNameSetConstraint<>(o == null ? null : valueFunction.apply(o), name));
    }

    /**
     * Every element is a valid named value. A null collection and a null element are invalid, so no {@link #notNull} or
     * {@link #noNullElements} is needed beside it; an empty collection is valid.
     */
    public <V extends NamedValue<?>> Constraints namedValueCollection(Collection<V> namedValues, String name) {
        return add(new NamedValueConstraints.NamedValueCollectionConstraint<>(namedValues, name));
    }

    public <V extends NamedValue<?>> Constraints namedValue(V namedValue, String name) {
        return namedValue(namedValue, Function.identity(), name);
    }

    public <O, V extends NamedValue<?>> Constraints namedValue(O o, Function<O, V> valueFunction, String name) {
        return add(new NamedValueConstraints.NamedValueConstraint<>(o, valueFunction, name));
    }

    /** Null-tolerant variant of {@link #namedValue}: a null value passes; a non-null one must be valid. */
    public <V extends NamedValue<?>> Constraints namedValueOrNull(V namedValue, String name) {
        return namedValueOrNull(namedValue, Function.identity(), name);
    }

    public <O, V extends NamedValue<?>> Constraints namedValueOrNull(O o, Function<O, V> valueFunction, String name) {
        return add(new NamedValueConstraints.NamedValueOrNullConstraint<>(o, valueFunction, name));
    }

    /**
     * A string naming a constant of {@code type}, such as an enum column read from storage: a blank
     * value passes (absent), a non-blank one must be exactly a constant's {@link Enum#name()}. Pair
     * with {@link #notBlank} when the value is required.
     */
    public <E extends Enum<E>> Constraints enumValue(String value, Class<E> type, String name) {
        return add(new EnumValueConstraint<>(value, type, name));
    }

    public Constraints notBlank(String value, String name) {
        return notBlank(value, Function.identity(), name);
    }

    public <T> Constraints notBlank(T t, Function<T, String> valueFunction, String name) {
        return add(new NotBlankConstraint<>(t, valueFunction, name));
    }

    /**
     * Asserts the string's length does not exceed {@code max} (inclusive), matching a
     * {@code VARCHAR(max)} column. Null values pass — pair with {@link #notNull} when
     * presence is also required.
     */
    public Constraints maxLength(String value, int max, String name) {
        return maxLength(value, Function.identity(), max, name);
    }

    public <T> Constraints maxLength(T t, Function<T, String> valueFunction, int max, String name) {
        return add(new StringLengthLessThanConstraint<>(t, valueFunction, max, name));
    }

    /**
     * Asserts that the extracted string matches the project's standard kebab-case
     * slug format — the same rule {@link com.naturalist.ddd.EntityName} subclasses
     * apply to their own {@code value} string. Use for value objects that wrap a
     * kebab slug (a {@code DomainId}, a future {@code Tag}, etc.) so the format
     * rule is declared once instead of re-derived per type.
     *
     * <p>Null and empty values fail. Pair with {@link #notBlank} when the diagnostic
     * message should distinguish &ldquo;missing&rdquo; from &ldquo;malformed&rdquo;.
     */
    public Constraints kebabFormat(String value, String name) {
        return kebabFormat(value, Function.identity(), name);
    }

    public <T> Constraints kebabFormat(T t, Function<T, String> valueFunction, String name) {
        return add(new KebabFormatConstraint<>(t, valueFunction, name));
    }

    /**
     * Asserts that the extracted string is a plausibly well-formed email address:
     * a single {@code @}, a non-empty local part, a dotted domain, no whitespace,
     * and no longer than 254 characters. This is a pragmatic sanity check for a
     * login or contact field, not RFC-perfect validation — the authoritative proof
     * of an address is a delivered message.
     *
     * <p>Null and empty values fail (the diagnostic distinguishes them), so a single
     * {@code email} constraint covers presence and format. Normalisation
     * (lower-casing, trimming) is a command-layer concern, not an invariant.
     */
    public Constraints email(String value, String name) {
        return email(value, Function.identity(), name);
    }

    public <T> Constraints email(T t, Function<T, String> valueFunction, String name) {
        return add(new EmailFormatConstraint<>(t, valueFunction, name));
    }

    /**
     * The typed form of {@link #email(String, String)} for an {@link EmailAddress}
     * component. Observes the same {@code EmailFormatConstraint} directly — rather than
     * reaching the address through the generic {@link #namedValue} path — so the metric
     * tag reads {@code constraint=EmailFormatConstraint} and the diagnostic names the
     * actual failure (null, empty, too long, malformed), exactly as a raw-string
     * {@code email} check does. A null address fails as a null carrier.
     */
    public Constraints emailAddress(EmailAddress address, String name) {
        return add(new EmailFormatConstraint<>(address, EmailAddress::value, name));
    }

    public <T> Constraints emailAddress(T t, Function<T, EmailAddress> valueFunction, String name) {
        return add(new EmailFormatConstraint<>(t, valueFunction.andThen(EmailAddress::value), name));
    }

    /**
     * Asserts a {@link WebAddress} is present and is an absolute {@code http(s)} address. Observes
     * {@code WebAddressFormatConstraint} directly, as {@link #emailAddress} does its format, so the
     * metric tag names the check. A null address fails as a null carrier.
     */
    public Constraints webAddress(WebAddress address, String name) {
        return add(new WebAddressFormatConstraint<>(address, WebAddress::value, name));
    }

    public <T> Constraints webAddress(T t, Function<T, WebAddress> valueFunction, String name) {
        return add(new WebAddressFormatConstraint<>(t, o -> {
            WebAddress address = valueFunction.apply(o);
            return address == null ? null : NamedValues.value(address);
        }, name));
    }

    public <R> Constraints notNull(R value, String name) {
        return notNull(value, Function.identity(), name);
    }

    public <T, R> Constraints notNull(T t, Function<T, R> valueFunction, String name) {
        return add(new NotNullConstraint<>(t, valueFunction, name));
    }

    /**
     * Rejects null, empty {@link Collection}, empty {@link java.util.Map}, and
     * empty {@link CharSequence}. Non-collection, non-null values pass. Pair with
     * a descent constraint (e.g. {@link #valueObjectCollection}) to assert both
     * "has elements" and "each element is valid".
     */
    public <R> Constraints notEmpty(R value, String name) {
        return notEmpty(value, Function.identity(), name);
    }

    public <T, R> Constraints notEmpty(T t, Function<T, R> valueFunction, String name) {
        return add(new NotEmptyConstraint<>(t, valueFunction, name));
    }

    /**
     * Asserts no element of the collection is null. A null or empty collection passes:
     * pair it with {@link #notNull} or {@link #notEmpty} when the collection is required.
     */
    public <C extends Collection<?>> Constraints noNullElements(C collection, String name) {
        return noNullElements(collection, Function.identity(), name);
    }

    public <T, C extends Collection<?>> Constraints noNullElements(T t, Function<T, C> valueFunction, String name) {
        return add(new NoNullElementsConstraint<>(t, valueFunction, name));
    }

    /**
     * Asserts the value is present and lies within {@code [min, max]} inclusive.
     * A null value fails — use {@link #inRangeOrNull} for a {@code @Nullable}
     * component. Either bound may be null to express a one-sided range — see
     * {@link #atLeast}, {@link #atMost} and {@link #greaterThan} for the
     * conventional spellings.
     */
    public <V extends Comparable<V>> Constraints inRange(V value, V min, V max, String name) {
        return inRange(value, Function.identity(), min, max, name);
    }

    public <T, V extends Comparable<V>> Constraints inRange(T t, Function<T, V> valueFunction, V min, V max, String name) {
        return add(new InRangeConstraint<>(t, valueFunction, min, false, max, name));
    }

    /**
     * Null-tolerant variant of {@link #inRange}. A null value passes; a present
     * value must lie within {@code [min, max]}.
     */
    public <V extends Comparable<V>> Constraints inRangeOrNull(V value, V min, V max, String name) {
        return inRangeOrNull(value, Function.identity(), min, max, name);
    }

    public <T, V extends Comparable<V>> Constraints inRangeOrNull(T t, Function<T, V> valueFunction, V min, V max, String name) {
        return add(new InRangeOrNullConstraint<>(t, valueFunction, min, false, max, name));
    }

    /** Asserts the value is present and greater than or equal to {@code min}. */
    public <V extends Comparable<V>> Constraints atLeast(V value, V min, String name) {
        return inRange(value, Function.identity(), min, null, name);
    }

    public <T, V extends Comparable<V>> Constraints atLeast(T t, Function<T, V> valueFunction, V min, String name) {
        return inRange(t, valueFunction, min, null, name);
    }

    /** Null-tolerant variant of {@link #atLeast}. */
    public <V extends Comparable<V>> Constraints atLeastOrNull(V value, V min, String name) {
        return inRangeOrNull(value, Function.identity(), min, null, name);
    }

    public <T, V extends Comparable<V>> Constraints atLeastOrNull(T t, Function<T, V> valueFunction, V min, String name) {
        return inRangeOrNull(t, valueFunction, min, null, name);
    }

    /** Asserts the value is present and less than or equal to {@code max}. */
    public <V extends Comparable<V>> Constraints atMost(V value, V max, String name) {
        return inRange(value, Function.identity(), null, max, name);
    }

    public <T, V extends Comparable<V>> Constraints atMost(T t, Function<T, V> valueFunction, V max, String name) {
        return inRange(t, valueFunction, null, max, name);
    }

    /** Null-tolerant variant of {@link #atMost}. */
    public <V extends Comparable<V>> Constraints atMostOrNull(V value, V max, String name) {
        return inRangeOrNull(value, Function.identity(), null, max, name);
    }

    public <T, V extends Comparable<V>> Constraints atMostOrNull(T t, Function<T, V> valueFunction, V max, String name) {
        return inRangeOrNull(t, valueFunction, null, max, name);
    }

    /**
     * Asserts the value is present and strictly greater than {@code min} — the
     * exclusive counterpart of {@link #atLeast} (a positive amount is
     * {@code greaterThan(amount, ZERO, ...)}).
     */
    public <V extends Comparable<V>> Constraints greaterThan(V value, V min, String name) {
        return greaterThan(value, Function.identity(), min, name);
    }

    public <T, V extends Comparable<V>> Constraints greaterThan(T t, Function<T, V> valueFunction, V min, String name) {
        return add(new InRangeConstraint<>(t, valueFunction, min, true, null, name));
    }

    /** Null-tolerant variant of {@link #greaterThan}. */
    public <V extends Comparable<V>> Constraints greaterThanOrNull(V value, V min, String name) {
        return greaterThanOrNull(value, Function.identity(), min, name);
    }

    public <T, V extends Comparable<V>> Constraints greaterThanOrNull(T t, Function<T, V> valueFunction, V min, String name) {
        return add(new InRangeOrNullConstraint<>(t, valueFunction, min, true, null, name));
    }

    /**
     * Generic boolean predicate constraint — fires a violation under
     * {@code name} when {@code value} is {@code false}. Use for invariants
     * that don't fit any of the type-specific constraints (e.g. cross-field
     * consistency rules expressed as a domain-specific predicate method on
     * the owning record). Compose with {@link #whenNotNull} when the
     * predicate depends on a nullable field's presence.
     */
    public Constraints isTrue(boolean value, String name) {
        return add(new IsTrueConstraint(value, name));
    }

    /**
     * By-function form of {@link #isTrue(boolean, String)}: fires a violation under {@code name} when
     * {@code predicate} does not hold for {@code o} — {@code isTrue(plant, Plant::hasSpecies, "hasSpecies")}, named
     * after the predicate method. The predicate runs only on a non-null {@code o}; a null {@code o} passes, so pair it
     * with the constraint that checks {@code o} itself ({@code readModel(plant, "plant")}), which counts the null once.
     */
    public <O> Constraints isTrue(@Nullable O o, Predicate<O> predicate, String name) {
        return add(new IsTrueOfConstraint<>(o, predicate, name));
    }

    /**
     * The negated twin of {@link #isTrue}: fires a violation under {@code name} when
     * {@code value} is {@code true}. Exists so the name can stay the predicate method's own
     * name when that predicate reads positively — {@code isFalse(token.isConsumed(), "isConsumed")}
     * tags the metric with the method a reviewer can open, where
     * {@code isTrue(!token.isConsumed(), "notConsumed")} would have to invent one.
     */
    public Constraints isFalse(boolean value, String name) {
        return add(new IsFalseConstraint(value, name));
    }

    /**
     * Conditional constraint guard — runs the block only when {@code value} is
     * non-null. Constraints added inside the block are appended to the same
     * builder (flat, not nested). Use for invariants that are conditional on a
     * nullable field's presence — most commonly monotonic-fill rules where one
     * rank's presence implies another's.
     *
     * <p>Not a constraint type — no {@link Constraint} is created. This is pure
     * control flow over the builder.
     */
    public Constraints whenNotNull(@Nullable Object value, Consumer<Constraints> block) {
        return when(value != null, block);
    }

    /**
     * Conditional constraint guard — runs the block only when {@code condition} holds, the
     * general form of {@link #whenNotNull}. Constraints added inside the block are appended to
     * the same builder (flat, not nested). Use it to check a value's own facts only once the
     * check before it says the value is there, so each case is counted under one name:
     *
     * <pre>{@code
     * .isTrue(found.isPresent(), "accountKnown")
     * .when(found.isPresent(), c -> c
     *         .isTrue(naturalist.isPresent(), "naturalistLinked"))
     * }</pre>
     *
     * <p>Not a constraint type — no {@link Constraint} is created. This is pure
     * control flow over the builder.
     */
    public Constraints when(boolean condition, Consumer<Constraints> block) {
        if (condition) {
            block.accept(this);
        } else {
            skippedBlock = true;
        }
        return this;
    }

    public List<Constraint<?>> collected() {
        return Collections.unmodifiableList(constraints);
    }

    /** Whether a conditional block did not run, so that {@link #collected()} may lack rules the observable declares. */
    boolean skippedBlock() {
        return skippedBlock;
    }

    private Constraints add(Constraint<?> constraint) {
        constraints.add(constraint);
        return this;
    }

    /**
     * Fires a violation under {@code name} when {@code value} is empty or null: an acquired lookup
     * that must have found something before the method can go on.
     */
    public Constraints isPresent(Optional<?> value, String name) {
        return add(new IsPresentConstraint(value, name));
    }
}
