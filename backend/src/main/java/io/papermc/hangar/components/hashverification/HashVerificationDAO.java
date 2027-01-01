package io.papermc.hangar.components.hashverification;

import io.papermc.hangar.components.health.HealthReportTable;
import org.jdbi.v3.spring.JdbiRepository;
import org.jdbi.v3.sqlobject.config.RegisterConstructorMapper;
import org.jdbi.v3.sqlobject.customizer.BindBean;
import org.jdbi.v3.sqlobject.statement.GetGeneratedKeys;
import org.jdbi.v3.sqlobject.statement.SqlQuery;
import org.jdbi.v3.sqlobject.statement.SqlUpdate;

@JdbiRepository
@RegisterConstructorMapper(HealthReportTable.class)
interface HashVerificationDAO {

    @GetGeneratedKeys
    @SqlUpdate("""
        INSERT INTO hash_verification_reports (report, queued_by, queued_at, finished_at, status)
        VALUES (:report, :queuedBy, :queuedAt, :finishedAt, :status)
        """)
    HealthReportTable insert(@BindBean HealthReportTable report);

    @SqlUpdate("""
        UPDATE hash_verification_reports
        SET report = :report, finished_at = :finishedAt, status = :status
        WHERE id = :id
        """)
    void update(@BindBean HealthReportTable report);

    @SqlQuery("""
        SELECT id, report, queued_by, queued_at, finished_at, status
        FROM hash_verification_reports
        ORDER BY id DESC
        LIMIT 1
        """)
    HealthReportTable latest();
}
