package io.papermc.hangar.model.internal.versions;

import io.papermc.hangar.model.db.projects.ProjectTable;
import io.papermc.hangar.model.db.versions.ProjectVersionTable;
import org.checkerframework.checker.nullness.qual.Nullable;

public record FileHashError(String message, @Nullable Version version) {

    public static FileHashError forVersion(final String message, final ProjectTable project, final ProjectVersionTable version) {
        return new FileHashError(message, new Version(project.getOwnerName(), project.getSlug(), version.getVersionString()));
    }

    public record Version(String owner, String project, String version) {}
}
