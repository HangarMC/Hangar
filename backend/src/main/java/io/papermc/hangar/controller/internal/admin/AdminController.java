package io.papermc.hangar.controller.internal.admin;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import io.papermc.hangar.HangarComponent;
import io.papermc.hangar.components.images.service.AvatarService;
import io.papermc.hangar.controller.extras.pagination.PaginationType;
import io.papermc.hangar.controller.extras.pagination.SorterRegistry;
import io.papermc.hangar.controller.extras.pagination.annotations.ApplicableFilters;
import io.papermc.hangar.controller.extras.pagination.annotations.ApplicableSorters;
import io.papermc.hangar.controller.extras.pagination.annotations.ConfigurePagination;
import io.papermc.hangar.controller.extras.pagination.filters.log.LogActionFilter;
import io.papermc.hangar.controller.extras.pagination.filters.log.LogDateFilter;
import io.papermc.hangar.controller.extras.pagination.filters.log.LogPageFilter;
import io.papermc.hangar.controller.extras.pagination.filters.log.LogProjectFilter;
import io.papermc.hangar.controller.extras.pagination.filters.log.LogSubjectFilter;
import io.papermc.hangar.controller.extras.pagination.filters.log.LogUserFilter;
import io.papermc.hangar.controller.extras.pagination.filters.log.LogVersionFilter;
import io.papermc.hangar.db.dao.internal.table.roles.RolesDAO;
import io.papermc.hangar.exceptions.HangarApiException;
import io.papermc.hangar.model.api.PaginatedResult;
import io.papermc.hangar.model.api.requests.RequestPagination;
import io.papermc.hangar.model.common.NamedPermission;
import io.papermc.hangar.model.common.Permission;
import io.papermc.hangar.model.common.projects.Visibility;
import io.papermc.hangar.model.common.roles.GlobalRole;
import io.papermc.hangar.model.db.UserTable;
import io.papermc.hangar.model.db.projects.ProjectTable;
import io.papermc.hangar.model.db.roles.GlobalRoleTable;
import io.papermc.hangar.model.internal.admin.DayStats;
import io.papermc.hangar.model.internal.admin.StatsSummary;
import io.papermc.hangar.model.internal.api.requests.StringContent;
import io.papermc.hangar.model.internal.api.requests.admin.ChangeRoleForm;
import io.papermc.hangar.model.internal.logs.HangarLoggedAction;
import io.papermc.hangar.model.internal.logs.LogAction;
import io.papermc.hangar.model.internal.logs.contexts.UserContext;
import io.papermc.hangar.model.internal.versions.FileHashError;
import io.papermc.hangar.security.annotations.permission.PermissionRequired;
import io.papermc.hangar.security.annotations.ratelimit.RateLimit;
import io.papermc.hangar.security.annotations.unlocked.Unlocked;
import io.papermc.hangar.components.auth.service.AuthService;
import io.papermc.hangar.components.stats.StatService;
import io.papermc.hangar.service.internal.perms.roles.GlobalRoleService;
import io.papermc.hangar.service.internal.projects.ProjectAdminService;
import io.papermc.hangar.service.internal.projects.ProjectFactory;
import io.papermc.hangar.service.internal.projects.ProjectService;
import io.papermc.hangar.service.internal.users.UserService;
import io.papermc.hangar.service.internal.versions.ReviewService;
import io.papermc.hangar.components.hashverification.HashVerificationService;
import io.papermc.hangar.service.internal.versions.VersionService;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import static io.papermc.hangar.components.hashverification.HashVerificationService.*;

@Unlocked
@RestController
@RateLimit(path = "admin")
@RequestMapping("/api/internal/admin")
public class AdminController extends HangarComponent {

    private static final int MAX_STAT_RANGE_DAYS = 366;

    private final AuthService authService;
    private final StatService statService;
    private final UserService userService;
    private final ObjectMapper mapper;
    private final GlobalRoleService globalRoleService;
    private final ProjectFactory projectFactory;
    private final ProjectService projectService;
    private final ProjectAdminService projectAdminService;
    private final VersionService versionService;
    private final HashVerificationService hashVerificationService;
    private final ReviewService reviewService;
    private final RolesDAO rolesDAO;
    private final AvatarService avatarService;

    @Autowired
    public AdminController(final AuthService authService, final StatService statService, final UserService userService, final ObjectMapper mapper, final GlobalRoleService globalRoleService, final ProjectFactory projectFactory, final ProjectService projectService, final ProjectAdminService projectAdminService, final VersionService versionService, final HashVerificationService hashVerificationService, final ReviewService reviewService, final RolesDAO rolesDAO, final AvatarService avatarService) {
        this.authService = authService;
        this.statService = statService;
        this.userService = userService;
        this.mapper = mapper;
        this.globalRoleService = globalRoleService;
        this.projectFactory = projectFactory;
        this.projectService = projectService;
        this.projectAdminService = projectAdminService;
        this.versionService = versionService;
        this.hashVerificationService = hashVerificationService;
        this.reviewService = reviewService;
        this.rolesDAO = rolesDAO;
        this.avatarService = avatarService;
    }

    @ResponseStatus(HttpStatus.OK)
    @PostMapping(path = "/roles", consumes = MediaType.APPLICATION_JSON_VALUE)
    @PermissionRequired(NamedPermission.MANUAL_VALUE_CHANGES)
    @Transactional
    public void changeRoles(@RequestBody final List<@Valid ChangeRoleForm> roles) {
        for (final ChangeRoleForm role : roles) {
            this.rolesDAO.update(role.roleId(), role.title(), role.color(), role.rank());
        }
    }

    @ResponseStatus(HttpStatus.OK)
    @PostMapping(path = "/updateHashes")
    @PermissionRequired(NamedPermission.MANUAL_VALUE_CHANGES)
    @RateLimit(overdraft = 1, refillSeconds = RateLimit.MAX_REFILL_DELAY, refillTokens = 1)
    public List<FileHashError> updateHashes() {
        return this.versionService.updateFileHashes();
    }

    @ResponseStatus(HttpStatus.OK)
    @PostMapping(path = "/verifyHashes")
    @PermissionRequired(NamedPermission.MANUAL_VALUE_CHANGES)
    @RateLimit(overdraft = 1, refillSeconds = RateLimit.MAX_REFILL_DELAY, refillTokens = 1)
    public void verifyHashes() {
        this.hashVerificationService.queue(this.getHangarPrincipal().getName());
    }

    @GetMapping(path = "/verifyHashes")
    @PermissionRequired(NamedPermission.MANUAL_VALUE_CHANGES)
    public @Nullable HashVerificationService.Report getHashVerification() {
        return this.hashVerificationService.latest();
    }

    @ResponseStatus(HttpStatus.OK)
    @PostMapping(path = "/scanSafeLinks")
    @PermissionRequired(NamedPermission.MANUAL_VALUE_CHANGES)
    @RateLimit(overdraft = 1, refillSeconds = RateLimit.MAX_REFILL_DELAY, refillTokens = 1)
    public void approveVersionsWithSafeLinks() {
        this.reviewService.approveVersionsWithSafeLinks();
    }

    @ResponseStatus(HttpStatus.OK)
    @PostMapping(path = "/fixAvatars", produces = MediaType.TEXT_PLAIN_VALUE)
    @PermissionRequired(NamedPermission.MANUAL_VALUE_CHANGES)
    @RateLimit(overdraft = 1, refillSeconds = RateLimit.MAX_REFILL_DELAY, refillTokens = 1)
    public String fixAvatarUrls(@RequestParam(required = false) boolean force) {
        return this.avatarService.fixAvatarUrls(force) + "";
    }

    @PermissionRequired(NamedPermission.VIEW_STATS)
    @GetMapping(path = "/stats", produces = MediaType.APPLICATION_JSON_VALUE)
    @ApiResponses({
        @ApiResponse(responseCode = "200", content = @Content(array = @ArraySchema(schema = @Schema(implementation = DayStats.class)))),
    })
    public ArrayNode getStats(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) final LocalDate from, @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) final LocalDate to) {
        final LocalDate[] range = this.statRange(from, to);
        return this.mapper.valueToTree(this.statService.getStats(range[0], range[1]));
    }

    @PermissionRequired(NamedPermission.VIEW_STATS)
    @GetMapping(path = "/stats/summary", produces = MediaType.APPLICATION_JSON_VALUE)
    public StatsSummary getStatsSummary(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) final LocalDate from, @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) final LocalDate to) {
        final LocalDate[] range = this.statRange(from, to);
        return this.statService.getSummary(range[0], range[1]);
    }

    private LocalDate[] statRange(final @Nullable LocalDate from, final @Nullable LocalDate to) {
        LocalDate end = to != null ? to : LocalDate.now();
        LocalDate start = from != null ? from : end.minusDays(30);
        if (end.isBefore(start)) {
            end = start;
        }
        if (start.isBefore(end.minusDays(MAX_STAT_RANGE_DAYS))) {
            start = end.minusDays(MAX_STAT_RANGE_DAYS);
        }
        return new LocalDate[]{start, end};
    }

    @ResponseStatus(HttpStatus.OK)
    @PermissionRequired(NamedPermission.IS_STAFF)
    @PostMapping(value = "/lock-user/{user}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public void setUserLock(@PathVariable final UserTable user, @RequestParam final boolean locked, @RequestParam(required = false, defaultValue = "false") final boolean toggleProjectDeletion, @RequestBody @Valid final StringContent comment) {
        if (comment.getContent().length() > 1000) {
            throw new HangarApiException("Comment too long");
        }

        this.userService.setLocked(user, locked, comment.getContent());
        if (!toggleProjectDeletion || !this.getHangarPrincipal().isAllowedGlobal(Permission.DeleteProject)) {
            return;
        }

        for (final ProjectTable projectTable : this.projectService.getProjectTables(user.getUserId())) {
            if (locked) {
                this.projectFactory.softDelete(projectTable, comment.getContent());
            } else {
                this.projectAdminService.changeVisibility(projectTable.getProjectId(), Visibility.PUBLIC, comment.getContent());
            }
        }
    }

    @ResponseStatus(HttpStatus.OK)
    @PermissionRequired(NamedPermission.EDIT_ALL_USER_SETTINGS)
    @PostMapping(value = "/user/{user}/rename", consumes = MediaType.APPLICATION_JSON_VALUE)
    public void renameUser(@PathVariable final UserTable user, @RequestBody @Valid final StringContent newName) {
        final String oldName = user.getName();
        this.authService.renameUser(user, newName.getContent());
        this.actionLogger.user(LogAction.USER_RENAMED.create(UserContext.of(user.getUserId()), newName.getContent(), oldName));
    }

    @ResponseStatus(HttpStatus.OK)
    @PermissionRequired(NamedPermission.MANUAL_VALUE_CHANGES)
    @PostMapping(value = "/yeet/{user}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public void yeetusDeletus(@PathVariable final UserTable user, @RequestBody @Valid final StringContent comment) {
        if (comment.getContent().length() > 1000) {
            throw new HangarApiException("Comment too long");
        }

        try {
            this.userService.delete(user);
        } catch (final Exception e) {
            e.printStackTrace();
            throw new HangarApiException("Could not delete user", e);
        }
    }

    @GetMapping(value = "/log", produces = MediaType.APPLICATION_JSON_VALUE)
    @PermissionRequired(NamedPermission.REVIEWER)
    @ApplicableFilters({LogActionFilter.class, LogDateFilter.class, LogPageFilter.class, LogProjectFilter.class, LogSubjectFilter.class, LogUserFilter.class, LogVersionFilter.class})
    @ApplicableSorters(SorterRegistry.LOG_TIME)
    public PaginatedResult<HangarLoggedAction> getActionLog(@ConfigurePagination(defaultLimit = 50, maxLimit = 100) final @NotNull RequestPagination pagination) {
        if (pagination.getSorters().isEmpty()) {
            pagination.getSorters().put("-time", SorterRegistry.LOG_TIME.descending(PaginationType.DB));
        }
        return this.actionLogger.getLogs(pagination);
    }

    @ResponseStatus(HttpStatus.OK)
    @PermissionRequired(NamedPermission.EDIT_ALL_USER_SETTINGS)
    @PostMapping("/user/{user}/{role}")
    public void addRole(@PathVariable final UserTable user, @PathVariable final String role) {
        final GlobalRole globalRole = GlobalRole.byApiValue(role);
        if (globalRole.rank() == null) {
            throw new HangarApiException(HttpStatus.BAD_REQUEST, "Cannot add role with no rank");
        }

        final int rank = this.globalRoleService.getGlobalRoles(this.getHangarUserId()).stream().filter(r -> r.rank() != null).mapToInt(GlobalRole::rank).min().orElse(-1);
        if (rank == -1 || rank != 0 && globalRole.rank() < rank) {
            throw new HangarApiException(HttpStatus.BAD_REQUEST, "Cannot add role with higher rank than current highest role");
        }

        this.globalRoleService.addRole(new GlobalRoleTable(user.getUserId(), globalRole));
    }

    @ResponseStatus(HttpStatus.OK)
    @PermissionRequired(NamedPermission.EDIT_ALL_USER_SETTINGS)
    @DeleteMapping("/user/{user}/{role}")
    public void removeRole(@PathVariable final UserTable user, @PathVariable final String role) {
        final GlobalRole globalRole = GlobalRole.byApiValue(role);
        if (globalRole.rank() == null) {
            throw new HangarApiException(HttpStatus.BAD_REQUEST, "Cannot remove role with no rank");
        }

        final int rank = this.globalRoleService.getGlobalRoles(this.getHangarUserId()).stream().filter(r -> r.rank() != null).mapToInt(GlobalRole::rank).min().orElse(-1);
        if (rank == -1 || rank != 0 && globalRole.rank() < rank) {
            throw new HangarApiException(HttpStatus.BAD_REQUEST, "Cannot remove role with higher rank than current highest role");
        }

        this.globalRoleService.deleteRole(new GlobalRoleTable(user.getUserId(), globalRole));
    }
}
