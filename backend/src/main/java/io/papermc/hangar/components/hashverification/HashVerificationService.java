package io.papermc.hangar.components.hashverification;

import io.papermc.hangar.components.health.HealthReportTable;
import io.papermc.hangar.db.customtypes.JSONB;
import io.papermc.hangar.model.internal.versions.FileHashError;
import io.papermc.hangar.service.internal.versions.VersionService;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Service;

@Service
public class HashVerificationService {

    private static final Logger log = LoggerFactory.getLogger(HashVerificationService.class);

    private final HashVerificationDAO dao;
    private final VersionService versionService;
    private final TaskExecutor taskExecutor;

    @Autowired
    HashVerificationService(final HashVerificationDAO dao, final VersionService versionService, final TaskExecutor taskScheduler) {
        this.dao = dao;
        this.versionService = versionService;
        this.taskExecutor = taskScheduler;
    }

    public void queue(final String queuedBy) {
        HealthReportTable report = null;
        try {
            report = this.dao.insert(new HealthReportTable(queuedBy));
            final HealthReportTable queuedReport = report;
            this.taskExecutor.execute(() -> this.verify(queuedReport));
        } catch (final RuntimeException ex) {
            if (report != null) {
                this.fail(report);
            }
            throw ex;
        }
    }

    private void verify(final HealthReportTable report) {
        try {
            report.setReport(new JSONB(new Result(this.versionService.verifyFileHashes())));
            report.setStatus("done");
            report.setFinishedAt(OffsetDateTime.now());
            this.dao.update(report);
        } catch (final Exception ex) {
            log.warn("Error while verifying file hashes", ex);
            this.fail(report);
        }
    }

    private void fail(final HealthReportTable report) {
        report.setReport(null);
        report.setFinishedAt(OffsetDateTime.now());
        report.setStatus("failed");
        this.dao.update(report);
    }

    public @Nullable Report latest() {
        final HealthReportTable report = this.dao.latest();
        if (report == null) {
            return null;
        }
        final Result result = report.getReport() == null || report.getReport().isNull() ? null : Objects.requireNonNull(report.getReport().get(Result.class), "Invalid hash verification report");
        return new Report(report.getQueuedBy(), report.getQueuedAt(), report.getFinishedAt(), report.getStatus(), result == null ? null : result.errors());
    }

    public record Result(List<FileHashError> errors) {}

    public record Report(String queuedBy, OffsetDateTime queuedAt, @Nullable OffsetDateTime finishedAt, String status, @Nullable List<FileHashError> errors) {}
}
