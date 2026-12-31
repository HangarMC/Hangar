package io.papermc.hangar.service.internal.versions;

import io.papermc.hangar.HangarComponent;
import io.papermc.hangar.components.index.IndexService;
import io.papermc.hangar.db.dao.internal.table.projects.ProjectsDAO;
import io.papermc.hangar.db.dao.internal.table.versions.ProjectVersionsDAO;
import io.papermc.hangar.db.dao.internal.table.versions.downloads.ProjectVersionDownloadsDAO;
import io.papermc.hangar.exceptions.HangarApiException;
import io.papermc.hangar.model.common.Platform;
import io.papermc.hangar.model.common.projects.Visibility;
import io.papermc.hangar.model.db.projects.ProjectTable;
import io.papermc.hangar.model.db.versions.ProjectVersionTable;
import io.papermc.hangar.model.db.versions.downloads.ProjectVersionDownloadTable;
import io.papermc.hangar.model.internal.logs.LogAction;
import io.papermc.hangar.model.internal.logs.contexts.VersionContext;
import io.papermc.hangar.model.internal.versions.FileHashError;
import io.papermc.hangar.components.stats.StatService;
import io.papermc.hangar.service.internal.file.FileService;
import io.papermc.hangar.service.internal.projects.ProjectFactory;
import io.papermc.hangar.service.internal.uploads.ProjectFiles;
import io.papermc.hangar.service.internal.visibility.ProjectVersionVisibilityService;
import io.papermc.hangar.service.internal.visibility.ProjectVisibilityService;
import io.papermc.hangar.util.CryptoUtils;
import io.papermc.hangar.util.StringUtils;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.checkerframework.checker.nullness.qual.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class VersionService extends HangarComponent {

    private final ProjectVersionsDAO projectVersionsDAO;
    private final ProjectVisibilityService projectVisibilityService;
    private final ProjectVersionVisibilityService projectVersionVisibilityService;
    private final ProjectVersionDownloadsDAO projectVersionDownloadsDAO;
    private final ProjectFiles projectFiles;
    private final ProjectsDAO projectsDAO;
    private final FileService fileService;
    private final StatService statService;
    private final IndexService indexService;

    @Autowired
    public VersionService(final ProjectVersionsDAO projectVersionDAO, final ProjectVisibilityService projectVisibilityService, final ProjectVersionVisibilityService projectVersionVisibilityService, final ProjectVersionDownloadsDAO projectVersionDownloadsDAO, final ProjectFiles projectFiles, final ProjectsDAO projectsDAO, final FileService fileService, final StatService statService, @Lazy final IndexService indexService) {
        this.projectVersionsDAO = projectVersionDAO;
        this.projectVisibilityService = projectVisibilityService;
        this.projectVersionVisibilityService = projectVersionVisibilityService;
        this.projectVersionDownloadsDAO = projectVersionDownloadsDAO;
        this.projectFiles = projectFiles;
        this.projectsDAO = projectsDAO;
        this.fileService = fileService;
        this.statService = statService;
        this.indexService = indexService;
    }

    @Transactional
    public List<FileHashError> updateFileHashes() {
        final List<FileHashError> errors = Collections.synchronizedList(new ArrayList<>());
        this.projectVersionDownloadsDAO.getDownloads().parallelStream().forEach(downloadTable -> {
            if (downloadTable.getHash() == null || downloadTable.getFileName() == null) {
                return;
            }

            final ProjectVersionTable versionTable = this.projectVersionsDAO.getProjectVersionTable(downloadTable.getVersionId());
            if (versionTable == null) {
                errors.add(new FileHashError("Download " + downloadTable.getId() + " has no version " + downloadTable.getVersionId(), null));
                return;
            }
            final ProjectTable projectTable = this.projectsDAO.getById(versionTable.getProjectId());
            if (projectTable == null) {
                errors.add(new FileHashError("Download " + downloadTable.getId() + " has no project " + versionTable.getProjectId(), null));
                return;
            }
            final Platform platform = downloadTable.getDownloadPlatform();
            final String versionPath = this.projectFiles.getVersionDir(projectTable.getOwnerName(), projectTable.getSlug(),
                versionTable.getVersionString(), platform, downloadTable.getFileName());
            if (!this.fileService.exists(versionPath)) {
                errors.add(FileHashError.forVersion("File does not exist at path " + versionPath, projectTable, versionTable));
                return;
            }

            final byte[] bytes;
            try {
                bytes = this.fileService.bytes(versionPath);
            } catch (final IOException e) {
                errors.add(FileHashError.forVersion("Error reading bytes of path " + versionPath, projectTable, versionTable));
                return;
            }

            final String hash = CryptoUtils.sha256ToHex(bytes);
            if (hash == null) {
                errors.add(FileHashError.forVersion("Could not generate hash for " + versionPath, projectTable, versionTable));
                return;
            }

            this.projectVersionDownloadsDAO.updateHash(downloadTable.getId(), hash);
        });
        return errors;
    }

    public List<FileHashError> verifyFileHashes() {
        final List<FileHashError> errors = new ArrayList<>();
        for (final ProjectVersionDownloadTable download : this.projectVersionDownloadsDAO.getDownloads()) {
            if (download.getFileName() == null && download.getExternalUrl() != null) {
                continue;
            }
            final ProjectVersionTable version = this.projectVersionsDAO.getProjectVersionTable(download.getVersionId());
            if (version == null) {
                errors.add(new FileHashError("Download " + download.getId() + " has no version " + download.getVersionId(), null));
                continue;
            }
            final ProjectTable project = this.projectsDAO.getById(version.getProjectId());
            if (project == null) {
                errors.add(new FileHashError("Download " + download.getId() + " has no project " + version.getProjectId(), null));
                continue;
            }
            if (download.getFileName() == null) {
                errors.add(FileHashError.forVersion("Download " + download.getId() + " has no file name or external URL", project, version));
                continue;
            }
            if (download.getHash() == null || download.getHash().isBlank()) {
                errors.add(FileHashError.forVersion("Download " + download.getId() + " has no SHA-256 hash", project, version));
                continue;
            }
            final String path = this.projectFiles.getVersionDir(project.getOwnerName(), project.getSlug(),
                version.getVersionString(), download.getDownloadPlatform(), download.getFileName());
            if (!this.fileService.exists(path)) {
                errors.add(FileHashError.forVersion("File does not exist for download " + download.getId() + " at path " + path, project, version));
                continue;
            }

            final String hash;
            try {
                hash = CryptoUtils.sha256ToHex(this.fileService.bytes(path));
            } catch (final IOException e) {
                errors.add(FileHashError.forVersion("Error reading download " + download.getId() + " at path " + path + ": " + e.getMessage(), project, version));
                continue;
            }
            if (hash == null) {
                errors.add(FileHashError.forVersion("Could not generate hash for download " + download.getId() + " at path " + path, project, version));
            } else if (!hash.equalsIgnoreCase(download.getHash())) {
                errors.add(FileHashError.forVersion("SHA-256 mismatch for download " + download.getId() + " at path " + path
                    + ": expected " + download.getHash() + ", actual " + hash, project, version));
            }
        }
        return errors;
    }

    public @Nullable ProjectVersionTable getProjectVersionTable(final Long versionId) {
        if (versionId == null) {
            return null;
        }
        return this.projectVersionVisibilityService.checkVisibility(this.projectVersionsDAO.getProjectVersionTable(versionId));
    }

    public @Nullable ProjectVersionTable getProjectVersionTable(final long projectId, final String versionString) {
        return this.projectVersionVisibilityService.checkVisibility(this.projectVersionsDAO.getProjectVersionTableWithProjectId(projectId, versionString));
    }

    public ProjectVersionTable requireProjectVersion(final long projectId, final long versionId) {
        final ProjectVersionTable version = this.projectVersionVisibilityService.checkVisibility(this.projectVersionsDAO.getProjectVersionTable(projectId, versionId));
        if (version == null) {
            throw new HangarApiException(HttpStatus.NOT_FOUND);
        }
        return version;
    }

    public @Nullable ProjectVersionTable getProjectVersionTable(final String slug, final String versionString) {
        return this.projectVersionVisibilityService.checkVisibility(this.projectVersionsDAO.getProjectVersionTableWithProjectSlug(slug, versionString));
    }

    public void updateProjectVersionTable(final ProjectVersionTable projectVersionTable) {
        this.projectVersionsDAO.update(projectVersionTable);
    }

    @Transactional
    public void softDeleteVersion(final ProjectTable project, final ProjectVersionTable pvt, final String comment) {
        if (pvt.getVisibility() == Visibility.SOFTDELETE) {
            return;
        }

        final List<ProjectVersionTable> projectVersionTables = this.projectVersionsDAO.getProjectVersions(project.getId());
        if (project.getVisibility() == Visibility.PUBLIC && projectVersionTables.stream().filter(pv -> pv.getVisibility() == Visibility.PUBLIC).count() <= 1 && pvt.getVisibility() == Visibility.PUBLIC) {
            this.projectVisibilityService.changeVisibility(project, Visibility.NEW, "Visibility reset to new because no public version exists");
        }

        // Append deletion suffix to allow creation of a new version under the same name
        int deletedId = -1;
        for (int i = 0; i < 10; i++) {
            if (this.projectVersionsDAO.getProjectVersion(pvt.getProjectId(), pvt.getVersionString() + ProjectFactory.SOFT_DELETION_SUFFIX + i) == null) {
                deletedId = i;
                break;
            }
        }
        if (deletedId == -1) {
            throw new HangarApiException(HttpStatus.BAD_REQUEST, "Version has been deleted too often");
        }

        final Visibility oldVisibility = pvt.getVisibility();
        this.projectVersionVisibilityService.changeVisibility(pvt, Visibility.SOFTDELETE, comment);
        this.actionLogger.version(LogAction.VERSION_DELETED.create(VersionContext.of(project.getId(), pvt.getId()), "Soft Delete: " + comment, oldVisibility.getTitle()));
        this.renameVersion(pvt, pvt.getVersionString() + ProjectFactory.SOFT_DELETION_SUFFIX + deletedId);
    }

    private void renameVersion(final ProjectVersionTable projectVersionTable, final String newName) {
        final String compactNewName = StringUtils.compact(newName);
        final String oldVersion = projectVersionTable.getVersionString();
        projectVersionTable.setVersionString(compactNewName);
        this.projectVersionsDAO.update(projectVersionTable);

        final ProjectTable project = this.projectsDAO.getById(projectVersionTable.getProjectId());
        this.projectFiles.renameVersion(project.getOwnerName(), project.getSlug(), oldVersion, compactNewName);

        this.indexService.updateVersion(projectVersionTable.getVersionId());
    }

    @Transactional
    public void hardDeleteVersion(final ProjectTable pt, final ProjectVersionTable pvt, final String comment) {
        final List<ProjectVersionTable> projectVersionTables = this.projectVersionsDAO.getProjectVersions(pt.getId());
        final boolean hasOtherPublicVersion = projectVersionTables.stream().filter(pv -> pv.getId() != pvt.getId()).anyMatch(pv -> pv.getVisibility() == Visibility.PUBLIC);
        if (!hasOtherPublicVersion && pt.getVisibility() == Visibility.PUBLIC) {
            this.projectVisibilityService.changeVisibility(pt, Visibility.NEW, "Visibility reset to new because no public version exists");
        }

        this.actionLogger.version(LogAction.VERSION_DELETED.create(VersionContext.of(pt.getId(), pvt.getId()), "Deleted: " + comment, pvt.getVisibility().getTitle()));
        this.projectVersionsDAO.delete(pvt);
        this.fileService.deleteDirectory(this.projectFiles.getVersionDir(pt.getOwnerName(), pt.getSlug(), pvt.getVersionString()));

        this.indexService.removeVersion(pvt.getVersionId());
    }

    @Transactional
    public void restoreVersion(final long projectId, final ProjectVersionTable pvt) {
        if (pvt.getVisibility() != Visibility.SOFTDELETE) {
            return;
        }

        final int suffixIndex = pvt.getVersionString().indexOf(ProjectFactory.SOFT_DELETION_SUFFIX);
        if (suffixIndex != -1) {
            final String newName = pvt.getVersionString().substring(0, suffixIndex);
            if (this.projectVersionsDAO.getProjectVersion(pvt.getProjectId(), newName) != null) {
                // Can't automatically rename
                throw new HangarApiException("version.error.oldNameTaken");
            }

            this.renameVersion(pvt, newName);
        }
        this.projectVersionVisibilityService.changeVisibility(pvt, Visibility.PUBLIC, "Version Restored");
        this.actionLogger.version(LogAction.VERSION_DELETED.create(VersionContext.of(projectId, pvt.getId()), "Version Restored", Visibility.SOFTDELETE.getTitle()));
        this.indexService.updateVersion(pvt.getVersionId());
    }

    public void trackDownload(final ProjectVersionTable pvt, final Platform platform) {
        this.statService.addVersionDownload(pvt, platform);
    }
}
