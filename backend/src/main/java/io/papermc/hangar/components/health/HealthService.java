package io.papermc.hangar.components.health;

import io.papermc.hangar.HangarComponent;
import io.papermc.hangar.components.health.model.FileSizeCheck;
import io.papermc.hangar.components.health.model.MissingFileCheck;
import io.papermc.hangar.components.health.model.UnhealthyProject;
import io.papermc.hangar.components.jobs.JobService;
import io.papermc.hangar.db.customtypes.JSONB;
import io.papermc.hangar.model.common.Platform;
import io.papermc.hangar.service.internal.file.FileService;
import io.papermc.hangar.service.internal.uploads.ProjectFiles;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Service;

@Service
class HealthService extends HangarComponent {

    private static final Logger log = org.slf4j.LoggerFactory.getLogger(HealthService.class);

    private final HealthDAO healthDAO;
    private final ProjectFiles projectFiles;
    private final FileService fileService;
    private final TaskExecutor taskExecutor;
    private final JobService jobService;

    @Autowired
    HealthService(final HealthDAO healthDAO, final ProjectFiles projectFiles, final FileService fileService, final TaskExecutor taskScheduler, final JobService jobService) {
        this.healthDAO = healthDAO;
        this.projectFiles = projectFiles;
        this.fileService = fileService;
        this.taskExecutor = taskScheduler;
        this.jobService = jobService;
    }

    private List<UnhealthyProject> getStaleProjects() {
        return this.healthDAO.getStaleProjects("'" + this.config.projects().staleAge().toSeconds() + " SECONDS'");
    }

    private List<UnhealthyProject> getNonPublicProjects() {
        return this.healthDAO.getNonPublicProjects();
    }

    private List<FileSizeCheck> getProjectsByFileSize() {
        return this.healthDAO.getProjectsByFileSize();
    }

    List<MissingFileCheck> getVersionsWithMissingFiles(final HealthReportTable healthReport) {
        final List<HealthDAO.VersionFileCheck> missingFileChecks = this.healthDAO.getVersionsForMissingFiles();
        final List<MissingFileCheck> missingFiles = new ArrayList<>();
        for (int index = 0; index < missingFileChecks.size(); index++) {
            final HealthDAO.VersionFileCheck missingFileCheck = missingFileChecks.get(index);
            if (index % 10 == 0) {
                healthReport.setStatus("checking missing files (" + (index + 1) + "/" + missingFileChecks.size() + ")");
                this.healthDAO.updateHealthReport(healthReport);
            }
            final List<Platform> platforms = missingFileCheck.platforms();
            final List<Platform> missingFilePlatforms = new ArrayList<>();
            final List<String> missingFileNames = new ArrayList<>();
            final List<String> fileNames = missingFileCheck.fileNames();
            for (int i = 0; i < platforms.size(); i++) {
                final Platform platform = platforms.get(i);
                final String path = this.projectFiles.getVersionDir(missingFileCheck.namespace().getOwner(), missingFileCheck.namespace().getSlug(), missingFileCheck.versionString(), missingFileCheck.downloadPlatforms().get(i));
                if (!this.fileService.exists(this.fileService.resolve(path, fileNames.get(i)))) {
                    missingFilePlatforms.add(platform);
                    missingFileNames.add(fileNames.get(i));
                }
            }

            if (!missingFilePlatforms.isEmpty()) {
                missingFiles.add(new MissingFileCheck(missingFileCheck.namespace(), missingFileCheck.versionString(), missingFilePlatforms, missingFileNames));
            }
        }
        return missingFiles;
    }

    private void createNewReport(final HealthReportTable healthReport) {
        healthReport.setStatus("checking stale projects");
        this.healthDAO.updateHealthReport(healthReport);

        final List<UnhealthyProject> staleProjects = this.getStaleProjects();
        healthReport.setStatus("checking non public projects");
        this.healthDAO.updateHealthReport(healthReport);

        final List<UnhealthyProject> nonPublicProjects = this.getNonPublicProjects();
        healthReport.setStatus("checking missing files");
        this.healthDAO.updateHealthReport(healthReport);

        final List<FileSizeCheck> fileSizeChecks = this.getProjectsByFileSize();
        healthReport.setStatus("checking file sizes");
        this.healthDAO.updateHealthReport(healthReport);

        final List<MissingFileCheck> missingFiles = this.getVersionsWithMissingFiles(healthReport);
        healthReport.setFinishedAt(OffsetDateTime.now());
        healthReport.setReport(new JSONB(new HealthReport(staleProjects, missingFiles, nonPublicProjects, fileSizeChecks, null, null, OffsetDateTime.now())));
        healthReport.setStatus("done");
        this.healthDAO.updateHealthReport(healthReport);
    }

    void queueNewReport() {
        final HealthReportTable healthReportTable = this.healthDAO.insertHealthReport(new HealthReportTable(this.getHangarPrincipal().getName()));
        this.taskExecutor.execute(() -> {
            try {
                this.createNewReport(healthReportTable);
            } catch (final Exception ex) {
                log.warn("Error while creating health report", ex);
            }
        });
    }

    HealthReport.@Nullable FinishedOrPendingHealthReport getReport() {
        final HealthReportTable healthReportTable = this.healthDAO.getHealthReport();
        if (healthReportTable == null) {
            return null;
        }

        if (healthReportTable.getFinishedAt() != null) {
            final HealthReport healthReport = healthReportTable.getReport().get(HealthReport.class);
            healthReport.erroredJobs().addAll(this.jobService.getErroredJobs());
            healthReport.scheduledTasks().addAll(this.jobService.getScheduledTasks());
            return new HealthReport.FinishedOrPendingHealthReport(healthReport, null);
        } else {
            final var pending = new HealthReport.PendingHealthReport(healthReportTable.getQueuedBy(), healthReportTable.getQueuedAt().toString(), healthReportTable.getStatus());
            return new HealthReport.FinishedOrPendingHealthReport(null, pending);
        }
    }
}
