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
import io.swagger.v3.oas.models.media.Schema;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Marks every property that is always included when serializing a model as required.
 * Whether a property may be {@code null} is unrelated and handled by swagger itself via {@code @Nullable}.
 */
@Component
public class RequiredPropertiesModelConverter implements ModelConverter {

    private final ObjectMapper mapper;

    public RequiredPropertiesModelConverter(final ObjectMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public Schema<?> resolve(final AnnotatedType type, final ModelConverterContext context, final Iterator<ModelConverter> chain) {
        if (!chain.hasNext()) {
            return null;
        }
        final Schema<?> schema = chain.next().resolve(type, context, chain);
        if (schema == null || schema.getProperties() == null || schema.getProperties().isEmpty() || type.getType() == null) {
            return schema;
        }

        final JavaType javaType = this.mapper.constructType(type.getType());
        if (javaType.isContainerType() || javaType.isEnumType() || javaType.getRawClass().getName().startsWith("java.")) {
            return schema;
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
            if (schema.getProperties().containsKey(property.getName()) && isAlwaysSerialized(config, beanClass, beanInclusion, property)) {
                required.add(property.getName());
            }
        }
        schema.setRequired(required.isEmpty() ? null : new ArrayList<>(required));
        return schema;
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
}
