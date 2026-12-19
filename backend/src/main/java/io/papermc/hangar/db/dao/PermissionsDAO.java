package io.papermc.hangar.db.dao;

import io.papermc.hangar.model.common.Permission;
import io.papermc.hangar.model.db.UserTable;
import java.util.Map;
import org.jdbi.v3.spring.JdbiRepository;
import org.jdbi.v3.sqlobject.config.RegisterConstructorMapper;
import org.jdbi.v3.sqlobject.config.ValueColumn;
import org.jdbi.v3.sqlobject.statement.SqlQuery;
import org.jetbrains.annotations.NotNull;

@JdbiRepository
public interface PermissionsDAO {

    @SqlQuery("SELECT coalesce(gt.permission, B'0'::bit(64))::bigint perm_value" +
        " FROM users u " +
        "     LEFT JOIN global_trust gt ON u.id = gt.user_id" +
        " WHERE u.id = :userId OR lower(u.name) = lower(:userName)")
    Permission _getGlobalPermission(Long userId, String userName);

    default Permission getGlobalPermission(final long userId) {
        return this._getGlobalPermission(userId, null);
    }

    default Permission getGlobalPermission(final @NotNull String userName) {
        return this._getGlobalPermission(null, userName);
    }

    @SqlQuery("""
        with p as (SELECT p.id as id, p.owner_id as owner_id from projects p where lower(p.slug) = lower(:slug) OR p.id = :projectId)
        SELECT
            (coalesce((SELECT permission from global_trust where user_id = :userId), B'0'::bit(64)) |
            coalesce((SELECT permission from project_trust where user_id = :userId and project_id = p.id), B'0'::bit(64)) |
            coalesce((SELECT permission from organization_trust where user_id = :userId and organization_id = p.owner_id), B'0'::bit(64)))::bigint as perm_value
        FROM p;
    """)
    Permission _getProjectPermission(long userId, Long projectId, String slug);

    default Permission getProjectPermission(final long userId, final long projectId) {
        return this._getProjectPermission(userId, projectId, null);
    }

    default Permission getProjectPermission(final long userId, final String slug) {
        return this._getProjectPermission(userId, null, slug);
    }

    // like getProjectPermission but excluding global perms, used for membership checks
    @SqlQuery("""
        with p as (SELECT p.id as id, p.owner_id as owner_id from projects p where p.id = :projectId)
        SELECT
            (coalesce((SELECT permission from project_trust where user_id = :userId and project_id = p.id), B'0'::bit(64)) |
            coalesce((SELECT permission from organization_trust where user_id = :userId and organization_id = p.owner_id), B'0'::bit(64)))::bigint as perm_value
        FROM p;
    """)
    Permission getProjectMembershipPermission(long userId, long projectId);

    @ValueColumn("permission")
    @RegisterConstructorMapper(UserTable.class)
    @SqlQuery("SELECT u.*, (coalesce(gt.permission, B'0'::bit(64)) | coalesce(pt.permission, B'0'::bit(64)) | coalesce(ot.permission, B'0'::bit(64)))::bigint AS permission" +
        "   FROM users u" +
        "       JOIN project_trust pt ON u.id = pt.user_id" +
        "       JOIN projects p ON pt.project_id = p.id" +
        "       LEFT JOIN global_trust gt ON u.id = gt.user_id" +
        "       LEFT JOIN organization_trust ot ON u.id = ot.user_id AND ot.organization_id = p.owner_id" +
        "   WHERE pt.project_id = :projectId")
    Map<UserTable, Permission> getProjectMemberPermissions(long projectId);

    @SqlQuery("SELECT (coalesce(gt.permission, B'0'::bit(64)) | coalesce(ot.permission, B'0'::bit(64)))::bigint AS perm_value" +
        " FROM users u " +
        "     LEFT JOIN organizations o ON o.name = :orgName OR o.id = :orgId" +
        "     LEFT JOIN global_trust gt ON u.id = gt.user_id" +
        "     LEFT JOIN organization_trust ot ON o.id = ot.organization_id AND ot.user_id = u.id" +
        " WHERE u.id = :userId")
    Permission _getOrganizationPermission(long userId, String orgName, Long orgId);

    default Permission getOrganizationPermission(final long userId, final String orgName) {
        return this._getOrganizationPermission(userId, orgName, null);
    }

    default Permission getOrganizationPermission(final long userId, final long orgId) {
        return this._getOrganizationPermission(userId, null, orgId);
    }

    @SqlQuery("SELECT coalesce(bit_or(upr.permissions), B'0'::bit(64))::bigint perm_value FROM user_project_roles upr WHERE upr.user_id = :userId")
    Permission getPossibleProjectPermissions(long userId);

    @SqlQuery("SELECT coalesce(bit_or(uor.permissions), B'0'::bit(64))::bigint perm_value FROM user_organization_roles uor WHERE uor.user_id = :userId")
    Permission getPossibleOrganizationPermissions(long userId);
}
