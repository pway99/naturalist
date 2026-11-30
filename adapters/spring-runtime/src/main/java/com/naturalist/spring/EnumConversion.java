package com.naturalist.spring;

import com.naturalist.ddd.Enums;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.core.convert.TypeDescriptor;
import org.springframework.core.convert.converter.GenericConverter;

import java.util.Locale;
import java.util.Set;

/**
 * Converts a request's text (a path variable, a request parameter) to an enum constant through {@link Enums#named}:
 * the constant whose name is the text, read in any case ({@code /insects/guild/pollinator} is {@code POLLINATOR}),
 * or {@code null} when none is. Only request text is read this way: {@link Enums#named} itself stays exact, since it
 * also reads stored data. Spring's own enum conversion throws on
 * an unknown name, an uncounted 400 before the handler runs; this hands {@code null} on, so the handler, which
 * declares the parameter {@code required = false}, observes it (B1, C1). {@link NamedValueConversion#register}
 * registers it, ahead of Spring's own.
 */
public final class EnumConversion implements GenericConverter {

    private static final Observer observer = Observer.forClass(EnumConversion.class);

    private static final Set<ConvertiblePair> PAIRS = Set.of(new ConvertiblePair(String.class, Enum.class));

    @Override
    public Set<ConvertiblePair> getConvertibleTypes() {
        return PAIRS;
    }

    /**
     * The constant named {@code source}, or null when none is: the exact name first, then its upper case. A target that names no concrete enum (a parameter
     * typed {@code Enum<?>} itself) cannot be read: counted at WARN, since our own handler declared it, and null.
     */
    @Override
    @SuppressWarnings({"unchecked", "rawtypes"})
    public @Nullable Object convert(@Nullable Object source, TypeDescriptor sourceType, TypeDescriptor targetType) {
        MethodObserver methodObserver = observer.forMethod("convert");
        if (methodObserver.arguments(i -> i
                .notNull(targetType, "targetType"))
                .observe(Level.WARN)
                .isNotValid()) {
            return null;
        }
        Class enumType = enumTypeOf(targetType.getType());
        if (methodObserver.state(i -> i
                .notNull(enumType, "enumType"))
                .observe(Level.WARN)
                .isNotValid()) {
            return null;
        }
        String text = (String) source;
        Object exact = Enums.named(enumType, text);
        return exact != null ? exact : Enums.named(enumType, StringUtils.upperCase(text, Locale.ROOT));
    }

    /** The enum {@code type} names: itself, or, for a constant with a body, the enum it subclasses; else null. */
    private static @Nullable Class<?> enumTypeOf(Class<?> type) {
        if (type.isEnum()) {
            return type;
        }
        Class<?> parent = type.getSuperclass();
        return parent != null && parent.isEnum() ? parent : null;
    }
}
