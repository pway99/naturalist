package com.naturalist.observability;

import java.io.Serializable;
import java.lang.invoke.SerializedLambda;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

/**
 * One rule of an observable's {@link Observable#invariants()}, named by the method it is about: a record's part
 * ({@code CladeInfo::placement}), or the method that computes a rule across parts
 * ({@code Sighting::participantsNotEmpty}). {@link Rules#only} and {@link Rules#except} take it.
 *
 * <p>It is always a method reference, so renaming the method renames the pick. It is {@link Serializable} only because
 * the compiler then keeps the name of the method it refers to. A lambda has no such name, and a check that picks by one
 * fails.
 */
@FunctionalInterface
public interface Rule<T> extends Serializable {

    /** What the method answers for {@code observable}. Never called: the rule is found by the method's name. */
    Object of(T observable);

    /** The name of the method a rule refers to; empty for anything but a method reference. */
    static Optional<String> nameOf(Rule<?> rule) {
        return rule == null ? Optional.empty() : Names.of(rule);
    }

    /** Each method reference in the code has a class of its own, so its name is read once. */
    final class Names {

        private static final String LAMBDA = "lambda$";

        private static final ClassValue<AtomicReference<Optional<String>>> READ = new ClassValue<>() {
            @Override
            protected AtomicReference<Optional<String>> computeValue(Class<?> type) {
                return new AtomicReference<>();
            }
        };

        private Names() {
        }

        private static Optional<String> of(Rule<?> rule) {
            AtomicReference<Optional<String>> read = READ.get(rule.getClass());
            Optional<String> name = read.get();
            if (name == null) {
                name = read(rule);
                read.set(name);
            }
            return name;
        }

        private static Optional<String> read(Rule<?> rule) {
            try {
                Method replace = rule.getClass().getDeclaredMethod("writeReplace");
                replace.setAccessible(true);
                return replace.invoke(rule) instanceof SerializedLambda reference
                        ? Optional.of(reference.getImplMethodName()).filter(name -> !name.startsWith(LAMBDA))
                        : Optional.empty();
            } catch (NoSuchMethodException | IllegalAccessException | InvocationTargetException | RuntimeException unnamed) {
                // an object of a class that is no method reference: the check that picks by it fails and is counted
                return Optional.empty();
            }
        }
    }
}
