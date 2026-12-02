package io.papermc.hangar;

import io.papermc.hangar.controller.helper.ControllerTest;
import io.swagger.v3.core.util.Json;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class OpenApiTest extends ControllerTest {

    @Test
    void testPublicOpenApi() throws Exception {
        String response = this.mockMvc.perform(get("/v3/api-docs/public"))
            .andExpect(status().is(200))
            .andReturn().getResponse().getContentAsString();

        JsonNode specification = Json.mapper().readTree(response);
        assertThat(specification.path("openapi").isTextual()).isTrue();

        JsonNode parameters = specification.path("paths").path("/api/v1/projects").path("get").path("parameters");
        assertThat(parameters.isArray()).isTrue();
        assertThat(parameters).anyMatch(parameter -> "sort".equals(parameter.path("name").asText()));
        assertThat(parameters).anyMatch(parameter -> "category".equals(parameter.path("name").asText()));
        assertThat(parameters).anyMatch(parameter -> "owner".equals(parameter.path("name").asText()));
        assertThat(parameters).anyMatch(parameter -> "limit".equals(parameter.path("name").asText()));
        assertThat(parameters).anyMatch(parameter -> "offset".equals(parameter.path("name").asText()));

        var parameterNames = StreamSupport.stream(parameters.spliterator(), false)
            .map(parameter -> parameter.path("name").asText())
            .toList();
        assertThat(parameterNames.indexOf("query")).isNotNegative().isLessThan(parameterNames.indexOf("q"));

        JsonNode projectRequired = specification.path("components").path("schemas").path("Project").path("required");
        assertThat(projectRequired).anyMatch(property -> "id".equals(property.asText()));
        assertThat(projectRequired).anyMatch(property -> "name".equals(property.asText()));
        assertThat(projectRequired).anyMatch(property -> "namespace".equals(property.asText()));
        assertThat(projectRequired).anyMatch(property -> "publishedAt".equals(property.asText()));
        assertThat(projectRequired).anyMatch(property -> "userActions".equals(property.asText()));

        JsonNode licenseProperties = specification.path("components").path("schemas").path("ProjectLicense").path("properties");
        JsonNode urlTypes = licenseProperties.path("url").path("type");
        assertThat(urlTypes).anyMatch(type -> "string".equals(type.asText()));
        assertThat(urlTypes).anyMatch(type -> "null".equals(type.asText()));
        assertThat(licenseProperties.path("type").path("type")).noneMatch(type -> "null".equals(type.asText()));

        assertNullable(specification, "Project", "mainPageContent", "memberNames");
        assertNullable(specification, "Version", "memberNames");
        assertNullable(specification, "ProjectLicense", "name");
        assertNullable(specification, "ProjectChannel", "description");
        assertNullable(specification, "ProjectSettings", "sponsors");
        assertNullable(specification, "LinkSection", "title");
        assertNullable(specification, "User", "tagline");

        JsonNode userActionTypes = specification.path("components").path("schemas").path("Project")
            .path("properties").path("userActions").path("anyOf");
        assertThat(userActionTypes).anyMatch(schema -> hasType(schema.path("type"), "null"));
    }

    private static void assertNullable(final JsonNode specification, final String schemaName, final String... properties) {
        JsonNode schema = specification.path("components").path("schemas").path(schemaName);
        assertThat(schema.isMissingNode()).as(schemaName).isFalse();
        for (String property : properties) {
            JsonNode required = schema.path("required");
            assertThat(required).as(schemaName + ".required").anyMatch(requiredProperty -> property.equals(requiredProperty.asText()));
            assertThat(hasType(schema.path("properties").path(property).path("type"), "null"))
                .as(schemaName + "." + property).isTrue();
        }
    }

    private static boolean hasType(final JsonNode types, final String type) {
        if (types.isArray()) {
            return StreamSupport.stream(types.spliterator(), false).anyMatch(value -> type.equals(value.asText()));
        }
        return type.equals(types.asText());
    }
}
