package io.papermc.hangar.controller.extras.resolvers.path.model;

import io.papermc.hangar.model.db.versions.ProjectVersionTable;
import io.papermc.hangar.service.internal.versions.VersionService;
import io.papermc.hangar.util.StringUtils;
import java.util.Map;
import org.jetbrains.annotations.NotNull;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.servlet.HandlerMapping;

@Component
public class ProjectVersionTableResolver extends HangarModelResolver<ProjectVersionTable> {

    private final VersionService versionService;

    @Autowired
    public ProjectVersionTableResolver(final VersionService versionService) {
        this.versionService = versionService;
    }

    @Override
    protected Class<ProjectVersionTable> modelType() {
        return ProjectVersionTable.class;
    }

    @Override
    protected ProjectVersionTable resolveParameter(final @NotNull String param, final NativeWebRequest request, final String name) {
        if ("versionId".equals(name)) {
            if (!StringUtils.isLong(param)) {
                return null;
            }
            final Object projectId = request.getAttribute("projectId", NativeWebRequest.SCOPE_REQUEST);
            final Object pathVariables = request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE, NativeWebRequest.SCOPE_REQUEST);
            final ProjectVersionTable version;
            if (projectId instanceof final Long id) {
                version = this.versionService.requireProjectVersion(id, Long.parseLong(param));
            } else if (pathVariables instanceof final Map<?, ?> variables && !variables.containsKey("projectId") && !variables.containsKey("project")) {
                version = this.versionService.getProjectVersionTable(Long.parseLong(param));
            } else {
                return null;
            }
            if (version != null) {
                request.setAttribute("versionId", version.getId(), NativeWebRequest.SCOPE_REQUEST);
            }
            return version;
        }
        return this.resolveParameter(param, request);
    }

    @Override
    protected ProjectVersionTable resolveParameter(final @NotNull String param, final NativeWebRequest request) {
        // Inside a project, the version string wins
        final Long projectId = request.getAttribute("projectId", NativeWebRequest.SCOPE_REQUEST) instanceof final Long id ? id : null;
        ProjectVersionTable projectVersionTable = projectId != null ? this.versionService.getProjectVersionTable(projectId, param) : null;
        if (projectVersionTable == null && this.supportsId(request) && StringUtils.isLong(param)) {
            projectVersionTable = this.versionService.getProjectVersionTable(Long.parseLong(param));
            if (projectVersionTable != null && projectId != null && projectVersionTable.getProjectId() != projectId) {
                projectVersionTable = null;
            }
        }

        if (projectVersionTable != null) {
            request.setAttribute("versionId", projectVersionTable.getId(), NativeWebRequest.SCOPE_REQUEST);
            return projectVersionTable;
        }

        return null;
    }
}
