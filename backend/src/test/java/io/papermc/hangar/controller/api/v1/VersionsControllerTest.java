package io.papermc.hangar.controller.api.v1;

import io.papermc.hangar.controller.helper.ControllerTest;
import io.papermc.hangar.controller.helper.TestData;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class VersionsControllerTest extends ControllerTest {

    @Test
    void testUpload() throws Exception {
        this.mockMvc.perform(this.uploadRequest("3.0", true)
                .with(this.apiKey(TestData.KEY_ADMIN)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.url", endsWith("/PaperMC/TestProject/versions/3.0")));
    }

    @Test
    void testUploadWithoutFiles() throws Exception {
        this.mockMvc.perform(this.uploadRequest("3.1", false)
                .with(this.apiKey(TestData.KEY_ADMIN)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message", is("Missing a file for platform(s): [PAPER]")))
            .andExpect(jsonPath("$.isHangarApiException", is(true)))
            .andExpect(jsonPath("$.httpError.statusCode", is(400)));
    }

    @Test
    void testUploadWithNullFilesField() throws Exception {
        this.mockMvc.perform(this.uploadRequest("3.5", "null")
                .with(this.apiKey(TestData.KEY_ADMIN)))
            .andExpect(status().isBadRequest())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.message", is("version.new.error.invalidNumberOfFiles")))
            .andExpect(jsonPath("$.isHangarApiException", is(true)))
            .andExpect(jsonPath("$.httpError.statusCode", is(400)));
    }

    private MockMultipartHttpServletRequestBuilder uploadRequest(final String version, final boolean externalUrl) {
        final String filesJson = "[{\"platforms\": [\"PAPER\"], \"externalUrl\": " + (externalUrl ? "\"https://google.com\"" : "null") + "}]";
        return this.uploadRequest(version, filesJson);
    }

    private MockMultipartHttpServletRequestBuilder uploadRequest(final String version, final String filesJson) {
        final String versionUpload = """
            {
              "version": "%s",
              "platformDependencies": {"PAPER": ["1.8.8"]},
              "files": %s,
              "channel": "Release"
            }
            """.formatted(version, filesJson);
        final MockMultipartFile versionUploadPart = new MockMultipartFile(
            "versionUpload",
            "",
            MediaType.APPLICATION_JSON_VALUE,
            versionUpload.getBytes(StandardCharsets.UTF_8)
        );
        return multipart("/api/v1/projects/TestProject/upload").file(versionUploadPart);
    }

    @Test
    void testGetVersion() throws Exception {
        this.mockMvc.perform(get("/api/v1/projects/TestProject/versions/1.0")
                .with(this.apiKey(TestData.KEY_ADMIN)))
            .andExpect(status().is(200))
            .andExpect(jsonPath("$.id", is((int) TestData.VERSION.getId())))
            .andExpect(jsonPath("$.name", is("1.0")));
    }

    @Test
    void testGetVersionById() throws Exception {
        this.mockMvc.perform(get("/api/v1/projects/TestProject/versions/" + TestData.VERSION.getId())
                .with(this.apiKey(TestData.KEY_ADMIN)))
            .andExpect(status().is(200))
            .andExpect(jsonPath("$.id", is((int) TestData.VERSION.getId())))
            .andExpect(jsonPath("$.name", is("1.0")));
    }

    @Test
    void testGetVersionByIdHidden() throws Exception {
        this.mockMvc.perform(get("/api/v1/projects/TestProject/versions/" + TestData.VERSION_HIDDEN.getId())
                .with(this.apiKey(TestData.KEY_ADMIN)))
            .andExpect(status().is(200))
            .andExpect(jsonPath("$.id", is((int) TestData.VERSION_HIDDEN.getId() )))
            .andExpect(jsonPath("$.name", is("2.0")));
    }

    @Test
    void testGetVersionByIdHidden2() throws Exception {
        this.mockMvc.perform(get("/api/v1/projects/TestProject/versions/" + TestData.VERSION_HIDDEN.getId()))
            .andExpect(status().is(404));
    }

    @Test
    void testGetVersionById2() throws Exception {
        this.mockMvc.perform(get("/api/v1/versions/" + TestData.VERSION.getId())
                .with(this.apiKey(TestData.KEY_ADMIN)))
            .andExpect(status().is(200))
            .andExpect(jsonPath("$.id", is((int) TestData.VERSION.getId())))
            .andExpect(jsonPath("$.name", is("1.0")));
    }

    @Test
    void testGetVersions() throws Exception {
        this.mockMvc.perform(get("/api/v1/projects/PrivateProject/versions")
                .with(this.apiKey(TestData.KEY_ADMIN)))
            .andExpect(status().is(200))
            .andExpect(jsonPath("$.pagination.count", is(0)));
    }

    @Test
    void testGetVersionsHiddenProject() throws Exception {
        this.mockMvc.perform(get("/api/v1/projects/PrivateProject/versions"))
            .andExpect(status().is(404));
    }

    @Test
    void testGetVersionsHiddenVersion() throws Exception {
        this.mockMvc.perform(get("/api/v1/projects/TestProject/versions"))
            .andExpect(status().is(200))
            .andExpect(jsonPath("$.pagination.count", is(1)))
            .andExpect(jsonPath("$.result[0].name", is("1.0")));
    }

    @Test
    void testGetLatestRelease() throws Exception {
        this.mockMvc.perform(get("/api/v1/projects/TestProject/latestrelease")
                .with(this.apiKey(TestData.KEY_ADMIN)))
            .andExpect(status().is(200))
            .andExpect(content().string("1.0"));
    }

    @Test
    @Disabled
    void testGetStats() throws Exception {
        // TODO testGetStats
        throw new RuntimeException();
    }

    @Test
    @Disabled
    void testDownload() throws Exception {
        // TODO testDownload
        throw new RuntimeException();
    }

    // Authorization tests for @VisibilityRequired annotation
    @Test
    void testGetHiddenVersionAsAdmin() throws Exception {
        // Admin should be able to see hidden versions
        this.mockMvc.perform(get("/api/v1/projects/TestProject/versions/" + TestData.VERSION_HIDDEN.getId())
                .with(this.apiKey(TestData.KEY_ADMIN)))
            .andExpect(status().is(200))
            .andExpect(jsonPath("$.name", is("2.0")));
    }

    @Test
    @Disabled // TODO wtf
    void testGetHiddenVersionWithSeeHiddenPermission() throws Exception {
        // User with SEE_HIDDEN permission should see hidden versions
        this.mockMvc.perform(get("/api/v1/projects/TestProject/versions/" + TestData.VERSION_HIDDEN.getId())
                .with(this.apiKey(TestData.KEY_SEE_HIDDEN)))
            .andExpect(status().is(200))
            .andExpect(jsonPath("$.name", is("2.0")));
    }

    @Test
    void testGetHiddenVersionWithoutPermission() throws Exception {
        // Regular user should get 404 for hidden version
        this.mockMvc.perform(get("/api/v1/projects/TestProject/versions/" + TestData.VERSION_HIDDEN.getId()))
            .andExpect(status().is(404));
    }

    @Test
    void testGetVersionsOfHiddenProjectAsAdmin() throws Exception {
        // Admin should see versions of hidden projects
        this.mockMvc.perform(get("/api/v1/projects/PrivateProject/versions")
                .with(this.apiKey(TestData.KEY_ADMIN)))
            .andExpect(status().is(200));
    }

    @Test
    void testGetVersionsOfHiddenProjectWithoutPermission() throws Exception {
        // Regular user should get 404 for hidden project versions
        this.mockMvc.perform(get("/api/v1/projects/PrivateProject/versions"))
            .andExpect(status().is(404));
    }

    // Authorization tests for @PermissionRequired, @Unlocked, @RequireAal annotations
    @Test
    void testUploadVersionWithoutPermission() throws Exception {
        // Projects without CREATE_VERSION permission are concealed
        this.mockMvc.perform(this.uploadRequest("3.2", true)
                .with(this.apiKey(TestData.KEY_PROJECT_ONLY)))
            .andExpect(status().isNotFound());
    }

    @Test
    void testUploadVersionWithoutAuth() throws Exception {
        this.mockMvc.perform(this.uploadRequest("3.3", true))
            .andExpect(status().isForbidden());
    }

    // Authorization tests for @Unlocked annotation
    @Test
    void testUploadVersionWithLockedUser() throws Exception {
        // Projects without CREATE_VERSION permission are concealed from locked users too
        this.mockMvc.perform(this.uploadRequest("3.4", true)
                .with(this.apiKey(TestData.KEY_BANNED)))
            .andExpect(status().isNotFound());
    }
}
