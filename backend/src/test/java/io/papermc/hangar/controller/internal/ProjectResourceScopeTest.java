package io.papermc.hangar.controller.internal;

import io.papermc.hangar.controller.helper.ControllerTest;
import io.papermc.hangar.controller.helper.TestData;
import io.papermc.hangar.db.dao.internal.table.members.ProjectMembersDAO;
import io.papermc.hangar.db.dao.internal.table.projects.ProjectChannelsDAO;
import io.papermc.hangar.db.dao.internal.table.roles.ProjectRolesDAO;
import io.papermc.hangar.db.dao.internal.table.versions.ProjectVersionsDAO;
import io.papermc.hangar.model.common.Color;
import io.papermc.hangar.model.common.MemberPermissions;
import io.papermc.hangar.model.common.Platform;
import io.papermc.hangar.model.db.members.ProjectMemberTable;
import io.papermc.hangar.model.db.projects.ProjectChannelTable;
import io.papermc.hangar.model.db.roles.ProjectRoleTable;
import io.papermc.hangar.model.db.versions.ProjectVersionTable;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ProjectResourceScopeTest extends ControllerTest {

    @Autowired
    private ProjectVersionsDAO versions;
    @Autowired
    private ProjectChannelsDAO channels;
    @Autowired
    private ProjectRolesDAO roles;
    @Autowired
    private ProjectMembersDAO members;

    @Test
    @Transactional
    void versionMutationsRejectIdsFromAnotherProject() throws Exception {
        final long projectId = TestData.PRIVATE_PROJECT.getId();
        final long versionId = TestData.VERSION.getId();
        final String base = "/api/internal/versions/version/" + projectId + "/" + versionId;
        final String originalDescription = this.versions.getProjectVersionTable(versionId).getDescription();
        final var originalPlatforms = this.versions.getProjectVersionTable(versionId).getPlatformsAsMap();
        this.grantProjectOwnership(projectId);

        this.mockMvc.perform(post(base + "/saveDescription").with(this.apiKey(TestData.KEY_PROJECT_OWNER))
                .contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"Changed\"}"))
            .andExpect(status().isNotFound());
        this.mockMvc.perform(post(base + "/savePlatformVersions").with(this.apiKey(TestData.KEY_PROJECT_OWNER))
                .contentType(MediaType.APPLICATION_JSON).content("{\"platform\":\"PAPER\",\"versions\":[\"1.8.8\"]}"))
            .andExpect(status().isNotFound());
        this.mockMvc.perform(post(base + "/savePluginDependencies").with(this.apiKey(TestData.KEY_PROJECT_OWNER))
                .contentType(MediaType.APPLICATION_JSON).content("{\"platform\":\"PAPER\",\"pluginDependencies\":[]}"))
            .andExpect(status().isNotFound());
        this.mockMvc.perform(post(base + "/pinned?value=true").with(this.apiKey(TestData.KEY_PROJECT_OWNER)))
            .andExpect(status().isNotFound());
        this.mockMvc.perform(post(base + "/pinned?value=false").with(this.apiKey(TestData.KEY_PROJECT_OWNER)))
            .andExpect(status().isNotFound());
        this.mockMvc.perform(post(base + "/delete").with(this.apiKey(TestData.KEY_PROJECT_OWNER))
                .contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"reason\"}"))
            .andExpect(status().isNotFound());
        this.mockMvc.perform(post(base + "/hardDelete").with(this.apiKey(TestData.KEY_ADMIN))
                .contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"reason\"}"))
            .andExpect(status().isNotFound());
        this.mockMvc.perform(post(base + "/restore").with(this.apiKey(TestData.KEY_ADMIN)))
            .andExpect(status().isNotFound());

        assertEquals(originalDescription, this.versions.getProjectVersionTable(versionId).getDescription());
        assertEquals(originalPlatforms, this.versions.getProjectVersionTable(versionId).getPlatformsAsMap());
    }

    @Test
    @Transactional
    void matchingVersionCanBeEdited() throws Exception {
        final long projectId = TestData.PROJECT.getId();
        final long versionId = TestData.VERSION.getId();
        this.mockMvc.perform(post("/api/internal/versions/version/" + projectId + "/" + versionId + "/saveDescription")
                .with(this.apiKey(TestData.KEY_ADMIN)).contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"Changed\"}"))
            .andExpect(status().isOk());
        assertEquals("Changed", this.versions.getProjectVersionTable(versionId).getDescription());
        final String base = "/api/internal/versions/version/" + projectId + "/" + versionId;
        this.mockMvc.perform(post(base + "/savePlatformVersions").with(this.apiKey(TestData.KEY_ADMIN))
                .contentType(MediaType.APPLICATION_JSON).content("{\"platform\":\"PAPER\",\"versions\":[\"1.8.8\"]}"))
            .andExpect(status().isOk());
        assertEquals(Set.of("1.8.8"), this.versions.getProjectVersionTable(versionId).getPlatformsAsMap().get(Platform.PAPER));
        this.mockMvc.perform(post(base + "/savePluginDependencies").with(this.apiKey(TestData.KEY_ADMIN))
                .contentType(MediaType.APPLICATION_JSON).content("{\"platform\":\"PAPER\",\"pluginDependencies\":[]}"))
            .andExpect(status().isOk());
        this.mockMvc.perform(post(base + "/pinned?value=true").with(this.apiKey(TestData.KEY_ADMIN)))
            .andExpect(status().isOk());
        this.mockMvc.perform(post(base + "/pinned?value=false").with(this.apiKey(TestData.KEY_ADMIN)))
            .andExpect(status().isOk());
    }

    @Test
    @Transactional
    void versionIdIsNotInterpretedAsANumericVersionName() throws Exception {
        final long projectId = TestData.PRIVATE_PROJECT.getId();
        final long otherVersionId = TestData.VERSION.getId();
        this.grantProjectOwnership(projectId);
        final long channelId = this.channels.getProjectChannels(projectId).getFirst().getId();
        final ProjectVersionTable version = this.versions.insert(new ProjectVersionTable(
            Long.toString(otherVersionId), "Original", projectId, channelId, TestData.USER_PROJECT_OWNER.getId(), Map.of()));

        this.mockMvc.perform(post("/api/internal/versions/version/" + projectId + "/" + otherVersionId + "/saveDescription")
                .with(this.apiKey(TestData.KEY_PROJECT_OWNER)).contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"Changed\"}"))
            .andExpect(status().isNotFound());
        assertEquals("Original", this.versions.getProjectVersionTable(version.getId()).getDescription());

        this.mockMvc.perform(post("/api/internal/versions/version/" + projectId + "/" + version.getId() + "/saveDescription")
                .with(this.apiKey(TestData.KEY_PROJECT_OWNER)).contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"Changed\"}"))
            .andExpect(status().isOk());
        assertEquals("Changed", this.versions.getProjectVersionTable(version.getId()).getDescription());
    }

    @Test
    @Transactional
    void channelMutationsRejectIdsFromAnotherProject() throws Exception {
        final long projectId = TestData.PRIVATE_PROJECT.getId();
        this.grantProjectOwnership(projectId);
        final ProjectChannelTable channel = this.channels.insert(new ProjectChannelTable("OtherChannel", "", Color.BLUE, TestData.PROJECT.getId(), Set.of()));
        final String form = "{\"id\":" + channel.getId() + ",\"name\":\"Changed\",\"description\":\"\",\"color\":\"#3b82f6\",\"flags\":[]}";

        this.mockMvc.perform(post("/api/internal/channels/" + projectId + "/edit").with(this.apiKey(TestData.KEY_PROJECT_OWNER))
                .contentType(MediaType.APPLICATION_JSON).content(form))
            .andExpect(status().isNotFound());
        this.mockMvc.perform(post("/api/internal/channels/" + projectId + "/delete/" + channel.getId())
                .with(this.apiKey(TestData.KEY_PROJECT_OWNER)))
            .andExpect(status().isNotFound());
        assertEquals("OtherChannel", this.channels.getProjectChannel(channel.getId()).getName());

        final ProjectChannelTable ownedChannel = this.channels.insert(new ProjectChannelTable("OwnChannel", "", Color.GREEN, projectId, Set.of()));
        final String ownedForm = "{\"id\":" + ownedChannel.getId() + ",\"name\":\"OwnChanged\",\"description\":\"\",\"color\":\"#22c55e\",\"flags\":[]}";
        this.mockMvc.perform(post("/api/internal/channels/" + projectId + "/edit").with(this.apiKey(TestData.KEY_PROJECT_OWNER))
                .contentType(MediaType.APPLICATION_JSON).content(ownedForm))
            .andExpect(status().isOk());
        assertEquals("OwnChanged", this.channels.getProjectChannel(ownedChannel.getId()).getName());

        this.mockMvc.perform(post("/api/internal/channels/" + TestData.PROJECT.getId() + "/edit").with(this.apiKey(TestData.KEY_ADMIN))
                .contentType(MediaType.APPLICATION_JSON).content(form))
            .andExpect(status().isOk());
        assertNotNull(this.channels.getProjectChannel(channel.getId()));
        assertEquals("Changed", this.channels.getProjectChannel(channel.getId()).getName());
    }

    private void grantProjectOwnership(final long projectId) {
        this.members.insert(new ProjectMemberTable(TestData.USER_PROJECT_OWNER.getId(), projectId));
        this.roles.insert(new ProjectRoleTable(TestData.USER_PROJECT_OWNER.getId(), MemberPermissions.PROJECT_OWNER, "Owner", true, true, projectId));
    }
}
