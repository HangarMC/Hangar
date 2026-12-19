package io.papermc.hangar.config;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.BeanDescription;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationConfig;
import com.fasterxml.jackson.databind.introspect.BeanPropertyDefinition;
import io.swagger.v3.core.converter.AnnotatedType;
import io.swagger.v3.core.converter.ModelConverter;
import io.swagger.v3.core.converter.ModelConverterContext;
import io.swagger.v3.oas.models.SpecVersion;
import io.swagger.v3.oas.models.media.JsonSchema;
import io.swagger.v3.oas.models.media.Schema;
import java.lang.annotation.Annotation;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;

/**
 * Adds two things to model schemas that swagger doesn't (fully) handle itself:
 * <ul>
 *     <li>non-nullable properties that are always included when serializing are marked as required</li>
 *     <li>properties whose field or getter is annotated with any {@code @Nullable} are optional and, if always serialized, nullable.
 *     Swagger only picks up declaration annotations, not type-use ones like checkerframework's or jspecify's.
 *     Properties that are omitted when null (e.g. {@code @JsonInclude(NON_NULL)}) are optional instead of nullable</li>
 * </ul>
 */
@Component
public class RequiredNullableModelConverter implements ModelConverter {

    private final ObjectMapper mapper;

    public RequiredNullableModelConverter(final ObjectMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public Schema<?> resolve(final AnnotatedType type, final ModelConverterContext context, final Iterator<ModelConverter> chain) {
        if (!chain.hasNext()) {
            return null;
        }
        final Schema<?> resolved = chain.next().resolve(type, context, chain);
        if (resolved == null || type.getType() == null) {
            return resolved;
        }
        // types resolved as ref only return a $ref, the actual model is stored in the context
        final Schema<?> schema = resolved.get$ref() != null ? context.getDefinedModels().get(resolved.get$ref().substring(resolved.get$ref().lastIndexOf('/') + 1)) : resolved;
        if (schema == null || schema.getProperties() == null || schema.getProperties().isEmpty()) {
            return resolved;
        }

        final JavaType javaType = type.getType() instanceof tools.jackson.databind.JavaType jackson3Type
            ? this.mapper.getTypeFactory().constructFromCanonical(jackson3Type.toCanonical())
            : this.mapper.constructType(type.getType());
        if (javaType.isContainerType() || javaType.isEnumType() || javaType.getRawClass().getName().startsWith("java.")) {
            return resolved;
        }

        final SerializationConfig config = this.mapper.getSerializationConfig();
        final BeanDescription description = config.introspect(javaType);
        final Class<?> beanClass = javaType.getRawClass();
        final JsonInclude.Value beanInclusion = description.findPropertyInclusion(config.getDefaultPropertyInclusion(beanClass));

        final Set<String> required = new LinkedHashSet<>();
        if (schema.getRequired() != null) {
            required.addAll(schema.getRequired());
        }
        for (final BeanPropertyDefinition property : description.findProperties()) {
            final Schema<?> propertySchema = schema.getProperties().get(property.getName());
            if (propertySchema == null) {
                continue;
            }
            final boolean nullable = isNullable(property) || isNullableSchema(propertySchema);
            if (nullable) {
                required.remove(property.getName());
            }
            // properties that are always serialized are also the only ones that can be serialized as null
            if (isAlwaysSerialized(config, beanClass, beanInclusion, property)) {
                if (nullable) {
                    schema.getProperties().put(property.getName(), makeNullable(propertySchema));
                } else {
                    required.add(property.getName());
                }
            }
        }
        schema.setRequired(required.isEmpty() ? null : new ArrayList<>(required));
        return resolved;
    }

    // mirrors how Jackson's PropertyBuilder determines the inclusion of a property
    private static boolean isAlwaysSerialized(final SerializationConfig config, final Class<?> beanClass, final JsonInclude.Value beanInclusion, final BeanPropertyDefinition property) {
        if (!property.couldSerialize() || property.getAccessor() == null) {
            return false;
        }
        final JsonInclude.Value inclusion = config.getDefaultInclusion(beanClass, property.getRawPrimaryType(), beanInclusion).withOverrides(property.findInclusion());
        final JsonInclude.Include valueInclusion = inclusion.getValueInclusion();
        return valueInclusion == JsonInclude.Include.ALWAYS || valueInclusion == JsonInclude.Include.USE_DEFAULTS;
    }

    private static boolean isNullable(final BeanPropertyDefinition property) {
        return Stream.of(property.getField(), property.getGetter())
            .map(member -> member == null ? null : member.getAnnotated())
            .anyMatch(RequiredNullableModelConverter::hasNullableAnnotation);
    }

    private static boolean isNullableSchema(final Schema<?> schema) {
        return Boolean.TRUE.equals(schema.getNullable())
            || schema.getTypes() != null && schema.getTypes().contains("null")
            || schema.getAnyOf() != null && schema.getAnyOf().stream().anyMatch(RequiredNullableModelConverter::isNullableSchema)
            || schema.getOneOf() != null && schema.getOneOf().stream().anyMatch(RequiredNullableModelConverter::isNullableSchema);
    }

    private static boolean hasNullableAnnotation(final Object member) {
        final List<Annotation> annotations = new ArrayList<>();
        if (member instanceof final Field field) {
            annotations.addAll(List.of(field.getAnnotations()));
            annotations.addAll(List.of(field.getAnnotatedType().getAnnotations()));
        } else if (member instanceof final Method method) {
            annotations.addAll(List.of(method.getAnnotations()));
            annotations.addAll(List.of(method.getAnnotatedReturnType().getAnnotations()));
        }
        return annotations.stream().anyMatch(a -> a.annotationType().getSimpleName().equals("Nullable"));
    }

    private static Schema<?> makeNullable(final Schema<?> property) {
        if (property.getSpecVersion() != SpecVersion.V31) {
            if (property.get$ref() == null) {
                property.setNullable(true);
            }
            return property;
        }
        if (property.get$ref() != null) {
            // siblings of $ref can't express nullability, wrap it instead
            final Schema<?> wrapper = new JsonSchema().anyOf(List.of(new JsonSchema().$ref(property.get$ref()), nullSchema()));
            wrapper.setDescription(property.getDescription());
            return wrapper;
        }
        if (property.getTypes() != null && !property.getTypes().isEmpty()) {
            property.addType("null");
        } else if (property.getAnyOf() != null || property.getOneOf() != null) {
            //noinspection rawtypes
            final List<Schema> alternatives = new ArrayList<>(property.getAnyOf() != null ? property.getAnyOf() : property.getOneOf());
            if (alternatives.stream().noneMatch(s -> s.getTypes() != null && s.getTypes().contains("null"))) {
                alternatives.add(nullSchema());
            }
            if (property.getAnyOf() != null) {
                property.setAnyOf(alternatives);
            } else {
                property.setOneOf(alternatives);
            }
        }
        return property;
    }

    private static Schema<?> nullSchema() {
        final Schema<?> schema = new JsonSchema();
        schema.addType("null");
        return schema;
    }
}
