package io.papermc.hangar.components.health;

import io.papermc.hangar.components.health.model.FileSizeCheck;
import io.papermc.hangar.components.health.model.MissingFileCheck;
import io.papermc.hangar.components.health.model.UnhealthyProject;
import io.papermc.hangar.components.jobs.db.JobTable;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

record HealthReport(List<UnhealthyProject> staleProjects,
                    List<MissingFileCheck> missingFiles,
                    List<UnhealthyProject> nonPublicProjects,
                    List<FileSizeCheck> fileSizes,
                    List<JobTable> erroredJobs,
                    List<JobTable> scheduledTasks,
                    OffsetDateTime generatedAt) {

    HealthReport(final List<UnhealthyProject> staleProjects,
                 final List<MissingFileCheck> missingFiles,
                 final List<UnhealthyProject> nonPublicProjects,
                 final List<FileSizeCheck> fileSizes,
                 final List<JobTable> erroredJobs,
                 final List<JobTable> scheduledTasks,
                 final OffsetDateTime generatedAt) {
        this.generatedAt = generatedAt;
        this.staleProjects = staleProjects;
        this.missingFiles = missingFiles;
        this.fileSizes = fileSizes;
        this.nonPublicProjects = nonPublicProjects;
        this.erroredJobs = Objects.requireNonNullElseGet(erroredJobs, ArrayList::new);
        this.scheduledTasks = Objects.requireNonNullElseGet(scheduledTasks, ArrayList::new);
    }

    record PendingHealthReport(String queuedBy, String queuedAt, String status) {
    }


    record FinishedOrPendingHealthReport(@Nullable HealthReport finished, @Nullable PendingHealthReport pending) {}
}
