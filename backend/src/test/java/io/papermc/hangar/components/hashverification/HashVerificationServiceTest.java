package io.papermc.hangar.components.hashverification;

import io.papermc.hangar.components.health.HealthReportTable;
import io.papermc.hangar.model.internal.versions.FileHashError;
import io.papermc.hangar.service.internal.versions.VersionService;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.core.task.TaskExecutor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class HashVerificationServiceTest {

    @Test
    void queuesVerificationAndStoresItsResults() {
        final HashVerificationDAO dao = mock(HashVerificationDAO.class);
        final VersionService versions = mock(VersionService.class);
        final AtomicReference<Runnable> task = new AtomicReference<>();
        final HashVerificationService service = new HashVerificationService(dao, versions, task::set);
        when(dao.insert(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(versions.verifyFileHashes()).thenReturn(List.of(new FileHashError("mismatch", null)));
        final AtomicReference<HealthReportTable> report = new AtomicReference<>();
        doAnswer(invocation -> {
            report.set(invocation.getArgument(0));
            return null;
        }).when(dao).update(any());

        service.queue("admin");
        verify(versions, never()).verifyFileHashes();
        task.get().run();
        assertEquals("done", report.get().getStatus());
        assertEquals("mismatch", report.get().getReport().get(HashVerificationService.Result.class).errors().getFirst().message());
        when(dao.latest()).thenReturn(report.get());
        assertEquals("mismatch", service.latest().errors().getFirst().message());
    }

    @Test
    void recordsFailure() {
        final HashVerificationDAO dao = mock(HashVerificationDAO.class);
        final VersionService versions = mock(VersionService.class);
        final TaskExecutor executor = Runnable::run;
        final HashVerificationService service = new HashVerificationService(dao, versions, executor);
        when(dao.insert(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(versions.verifyFileHashes()).thenThrow(new IllegalStateException("failed"));
        final AtomicReference<HealthReportTable> report = new AtomicReference<>();
        doAnswer(invocation -> {
            report.set(invocation.getArgument(0));
            return null;
        }).when(dao).update(any());

        service.queue("admin");
        assertEquals("failed", report.get().getStatus());
    }

    @Test
    void recordsRejectedTasksAsFailed() {
        final HashVerificationDAO dao = mock(HashVerificationDAO.class);
        final AtomicReference<HealthReportTable> report = new AtomicReference<>();
        when(dao.insert(any())).thenAnswer(invocation -> {
            report.set(invocation.getArgument(0));
            return report.get();
        });
        final TaskExecutor executor = task -> {
            throw new IllegalStateException("rejected");
        };
        final HashVerificationService service = new HashVerificationService(dao, mock(VersionService.class), executor);

        assertThrows(IllegalStateException.class, () -> service.queue("admin"));
        assertEquals("failed", report.get().getStatus());
        verify(dao).update(report.get());
    }
}
