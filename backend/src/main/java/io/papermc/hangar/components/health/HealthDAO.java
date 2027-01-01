package io.papermc.hangar.components.health;

import io.papermc.hangar.components.health.model.FileSizeCheck;
import io.papermc.hangar.components.health.model.UnhealthyProject;
import io.papermc.hangar.model.api.project.ProjectNamespace;
import io.papermc.hangar.model.common.Platform;
import java.util.List;
import org.jdbi.v3.core.enums.EnumStrategy;
import org.jdbi.v3.core.mapper.Nested;
import org.jdbi.v3.spring.JdbiRepository;
import org.jdbi.v3.sqlobject.config.RegisterConstructorMapper;
import org.jdbi.v3.sqlobject.config.UseEnumStrategy;
import org.jdbi.v3.sqlobject.customizer.BindBean;
import org.jdbi.v3.sqlobject.customizer.Define;
import org.jdbi.v3.sqlobject.statement.GetGeneratedKeys;
import org.jdbi.v3.sqlobject.statement.SqlQuery;
import org.jdbi.v3.sqlobject.statement.SqlUpdate;

@JdbiRepository
@RegisterConstructorMapper(UnhealthyProject.class)
@RegisterConstructorMapper(HealthReportTable.class)
interface HealthDAO {

    // TODO remove view, what about last_updated?
    @SqlQuery("""
         SELECT hp.owner_name "owner",
                  hp.slug,
                  hp.last_updated,
                  hp.visibility
           FROM home_projects hp
           WHERE hp.last_updated < (now() - interval <age>)
           ORDER BY hp.last_updated DESC
        """)
    List<UnhealthyProject> getStaleProjects(@Define("age") String staleAgeSeconds);

    // TODO remove view, what about last_updated?
    @SqlQuery("""
         SELECT hp.owner_name "owner",
                  hp.slug,
                  hp.last_updated,
                  hp.visibility
           FROM home_projects hp
           WHERE hp.visibility != 0
           ORDER BY hp.created_at DESC
        """)
    List<UnhealthyProject> getNonPublicProjects();

    @UseEnumStrategy(EnumStrategy.BY_ORDINAL)
    @RegisterConstructorMapper(VersionFileCheck.class)
    @SqlQuery("""
        SELECT pv.version_string,
               p.owner_name AS owner,
               p.slug,
               array_agg(pvd.file_name ORDER BY platform, pvd.id) AS filenames,
               array_agg(platform ORDER BY platform, pvd.id) AS platforms,
               array_agg(pvd.download_platform ORDER BY platform, pvd.id) AS download_platforms
        FROM project_versions pv
                 JOIN projects p ON p.id = pv.project_id
                 JOIN project_version_downloads pvd ON pvd.version_id = pv.id
                 CROSS JOIN unnest(pvd.platforms) AS platform
        WHERE pvd.file_name IS NOT NULL
        GROUP BY p.id, pv.id;""")
    List<VersionFileCheck> getVersionsForMissingFiles();

    record VersionFileCheck(@Nested ProjectNamespace namespace, String versionString, List<Platform> platforms,
                            List<String> fileNames, List<Platform> downloadPlatforms) {
    }

    @RegisterConstructorMapper(FileSizeCheck.class)
    @SqlQuery("""
        SELECT p.owner_name as owner, p.slug, sum(pvd.file_size) total_size, count(pvd.id) file_count
        FROM project_version_downloads pvd
            JOIN project_versions pv ON pvd.version_id = pv.id
            JOIN projects p ON pv.project_id = p.id
        WHERE pvd.file_size IS NOT NULL
        GROUP BY p.id
        ORDER BY total_size DESC;
        """)
    List<FileSizeCheck> getProjectsByFileSize();

    @GetGeneratedKeys
    @SqlUpdate("""
        INSERT INTO health_reports (report, queued_by, queued_at, finished_at, status)
        VALUES (:report, :queuedBy, :queuedAt, :finishedAt, :status)
        """)
    HealthReportTable insertHealthReport(@BindBean HealthReportTable healthReport);

    @SqlUpdate("""
        UPDATE health_reports
        SET report      = :report,
            queued_by   = :queuedBy,
            queued_at   = :queuedAt,
            finished_at = :finishedAt,
            status      = :status
        WHERE id = :id
        """)
    void updateHealthReport(@BindBean HealthReportTable healthReport);

    @SqlQuery("""
        SELECT id, report, queued_by, queued_at, finished_at, status
        FROM health_reports
        ORDER BY queued_at DESC
        LIMIT 1
        """)
    HealthReportTable getHealthReport();
}
