package io.papermc.hangar.service.internal.versions;

import io.papermc.hangar.HangarComponent;
import io.papermc.hangar.db.dao.internal.table.versions.PinnedProjectVersionsDAO;
import io.papermc.hangar.db.dao.internal.versions.HangarVersionsDAO;
import io.papermc.hangar.model.db.projects.ProjectTable;
import io.papermc.hangar.model.db.versions.PinnedProjectVersionTable;
import io.papermc.hangar.model.db.versions.ProjectVersionTable;
import io.papermc.hangar.model.internal.projects.HangarProject;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class PinnedVersionService extends HangarComponent {

    private final HangarVersionsDAO hangarVersionsDAO;
    private final PinnedProjectVersionsDAO pinnedProjectVersionsDAO;

    @Autowired
    public PinnedVersionService(final HangarVersionsDAO hangarVersionsDAO, final PinnedProjectVersionsDAO pinnedProjectVersionsDAO) {
        this.hangarVersionsDAO = hangarVersionsDAO;
        this.pinnedProjectVersionsDAO = pinnedProjectVersionsDAO;
    }

    public void addPinnedVersion(final ProjectTable project, final ProjectVersionTable version) {
        // TODO check if already pinned via channel
        this.pinnedProjectVersionsDAO.insert(new PinnedProjectVersionTable(project.getId(), version.getId()));
    }

    public void deletePinnedVersion(final ProjectTable project, final ProjectVersionTable version) {
        this.pinnedProjectVersionsDAO.deleteVersion(project.getId(), version.getId());
    }

    public List<HangarProject.PinnedVersion> getPinnedVersions(final long projectId) {
        return this.hangarVersionsDAO.getPinnedVersions(projectId);
    }
}
