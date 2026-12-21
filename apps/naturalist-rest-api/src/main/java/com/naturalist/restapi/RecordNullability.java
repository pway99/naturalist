package com.naturalist.restapi;

import com.naturalist.observability.Observer;
import io.swagger.v3.core.converter.AnnotatedType;
import io.swagger.v3.core.converter.ModelConverter;
import io.swagger.v3.core.converter.ModelConverterContext;
import io.swagger.v3.oas.models.media.Schema;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JavaType;

import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Says in the OpenAPI document which fields of a record the API always fills. Every record component is written
 * by Jackson, null or not, so every one is {@code required}; one annotated JSpecify {@code @Nullable} may be
 * {@code null}, and its schema says so. Without this every field of every payload would be optional in the
 * client's generated types, and the client would have to guess which ones the server always fills.
 *
 * <p>Swagger reads neither: it marks nothing required, and it does not read JSpecify's type-use annotation on a
 * record component.
 */
public final class RecordNullability implements ModelConverter {

    private static final Observer observer = Observer.forClass(RecordNullability.class);

    private static final String REF_PREFIX = "#/components/schemas/";

    @Override
    public @Nullable Schema resolve(AnnotatedType type, ModelConverterContext context, Iterator<ModelConverter> chain) {
        observer.arguments("resolve", i -> i
                .notNull(type, "type")
                .notNull(context, "context")
                .notNull(chain, "chain"))
                .throwWhenInvalid();
        Schema resolved = chain.hasNext() ? chain.next().resolve(type, context, chain) : null;
        Class<?> raw = rawClass(type.getType());
        if (resolved == null || raw == null || !raw.isRecord()) return resolved;
        Schema model = modelOf(resolved, context);
        if (model == null || model.getProperties() == null) return resolved;
        Map<String, Schema> properties = model.getProperties();
        List<String> required = new ArrayList<>();
        for (RecordComponent component : raw.getRecordComponents()) {
            Schema property = properties.get(component.getName());
            if (property == null) continue;
            if (component.getAnnotatedType().isAnnotationPresent(Nullable.class)) {
                properties.put(component.getName(), nullable(property));
            }
            required.add(component.getName());
        }
        model.setRequired(required);
        return resolved;
    }

    /** The model a resolved schema stands for: itself, or the defined model its reference names. */
    private static @Nullable Schema modelOf(Schema resolved, ModelConverterContext context) {
        String ref = resolved.get$ref();
        if (ref == null) return resolved;
        String name = ref.startsWith(REF_PREFIX) ? ref.substring(REF_PREFIX.length()) : ref;
        return context.getDefinedModels().get(name);
    }

    /** {@code property} widened to admit {@code null}: a reference becomes one of the reference or null. */
    private static Schema nullable(Schema property) {
        if (property.get$ref() != null) {
            Schema reference = new Schema<>().$ref(property.get$ref());
            Schema none = new Schema<>().types(Set.of("null"));
            return new Schema<>().oneOf(List.of(reference, none));
        }
        Set<String> types = new LinkedHashSet<>();
        if (property.getTypes() != null) types.addAll(property.getTypes());
        else if (property.getType() != null) types.add(property.getType());
        types.add("null");
        return property.types(types);
    }

    private static @Nullable Class<?> rawClass(@Nullable Type type) {
        if (type instanceof Class<?> c) return c;
        if (type instanceof JavaType javaType) return javaType.getRawClass();
        return null;
    }
}
