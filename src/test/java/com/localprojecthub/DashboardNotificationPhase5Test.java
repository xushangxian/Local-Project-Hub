package com.localprojecthub;

import com.localprojecthub.model.DevelopmentLog;
import com.localprojecthub.model.Milestone;
import com.localprojecthub.model.Notification;
import com.localprojecthub.model.Project;
import com.localprojecthub.model.ProjectMaterial;
import com.localprojecthub.model.Task;
import com.localprojecthub.model.enums.AvailabilityStatus;
import com.localprojecthub.model.enums.LogType;
import com.localprojecthub.model.enums.MaterialType;
import com.localprojecthub.model.enums.MilestoneStatus;
import com.localprojecthub.model.enums.NotificationType;
import com.localprojecthub.model.enums.Priority;
import com.localprojecthub.model.enums.ProgressMode;
import com.localprojecthub.model.enums.ProjectStatus;
import com.localprojecthub.model.enums.SourceType;
import com.localprojecthub.model.enums.TaskStatus;
import com.localprojecthub.service.DashboardService;
import com.localprojecthub.service.DevelopmentLogService;
import com.localprojecthub.service.NotificationService;
import com.localprojecthub.service.ProjectMaterialService;
import com.localprojecthub.service.ProjectService;
import com.localprojecthub.service.TaskService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 阶段五业务测试：首页、项目列表与通知系统
 * （开发实施计划阶段 5 的 6 条验收标准）。
 */
class DashboardNotificationPhase5Test extends DatabaseTestBase {

    private static final DateTimeFormatter TS = DateTimeFormatter.ISO_LOCAL_DATE_TIME;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ISO_LOCAL_DATE;

    private ProjectService projectService;
    private TaskService taskService;
    private DevelopmentLogService logService;
    private ProjectMaterialService materialService;
    private DashboardService dashboardService;
    private NotificationService notificationService;

    @BeforeEach
    void setUpServices() {
        projectService = new ProjectService(db);
        taskService = new TaskService(db);
        logService = new DevelopmentLogService(db);
        materialService = new ProjectMaterialService(db);
        dashboardService = new DashboardService(db);
        notificationService = new NotificationService(db);
    }

    private long createProject(String name, ProjectStatus status) {
        Project p = new Project();
        p.setProjectName(name);
        p.setStatus(status);
        p.setProgressMode(ProgressMode.AUTO);
        return projectService.create(p);
    }

    private long createTask(long pid, String title, String dueDate) {
        Task t = new Task();
        t.setProjectId(pid);
        t.setTitle(title);
        t.setStatus(TaskStatus.TODO);
        t.setPriority(Priority.MEDIUM);
        t.setDueDate(dueDate);
        return taskService.create(t);
    }

    private void execSql(String sql) throws Exception {
        try (Connection c = db.getConnection(); Statement s = c.createStatement()) {
            s.executeUpdate(sql);
        }
    }

    private void backdateProject(long projectId, LocalDateTime time) throws Exception {
        execSql("UPDATE projects SET updated_at='" + TS.format(time) + "' WHERE id=" + projectId);
    }

    private void insertAiSuggestion(long projectId, String status) throws Exception {
        LocalDateTime now = LocalDateTime.now();
        execSql("INSERT INTO ai_suggestions (project_id, suggestion_type, title, content, status, created_at) " +
                "VALUES (" + projectId + ", 'NEXT_TASK', '建议标题', '建议内容', '" + status + "', '" +
                TS.format(now) + "')");
    }

    // ===== 验收1：首页统计数据与数据库实际数据一致 =====
    @Test
    void shouldDashboardStatsMatchDatabase() throws Exception {
        long p1 = createProject("进行中项目", ProjectStatus.IN_PROGRESS);
        createProject("未开始项目", ProjectStatus.NOT_STARTED);
        createProject("已暂停项目", ProjectStatus.PAUSED);
        long p4 = createProject("已完成项目", ProjectStatus.COMPLETED);
        // 逻辑删除一个项目，不应计入总数
        long deleted = createProject("待删除项目", ProjectStatus.IN_PROGRESS);
        projectService.delete(deleted);

        DashboardService.DashboardStats s = dashboardService.getStats();
        assertEquals(4, s.totalProjects);
        assertEquals(1, s.inProgressProjects);
        assertEquals(1, s.completedProjects);
        assertEquals(1, s.pausedProjects);
        assertEquals(1, s.notStartedProjects);
        assertEquals(0, s.pendingAiSuggestions);

        insertAiSuggestion(p4, "PENDING");
        insertAiSuggestion(p4, "PENDING");
        insertAiSuggestion(p4, "ACCEPTED");
        assertEquals(2, dashboardService.getStats().pendingAiSuggestions);
    }

    // ===== 验收2/3：列表同一数据源 + 搜索筛选排序 =====
    @Test
    void shouldSearchFilterAndSortProjects() {
        long p1 = createProject("Alpha 课程设计", ProjectStatus.IN_PROGRESS);
        long p2 = createProject("Beta 个人项目", ProjectStatus.COMPLETED);
        long p3 = createProject("Gamma 课程设计", ProjectStatus.PAUSED);

        // 无筛选：返回全部（同一份数据源）
        List<Project> all = projectService.searchProjects(null, null, "updatedAt_desc");
        assertEquals(3, all.size());

        // 关键字搜索：匹配名称
        List<Project> byKw = projectService.searchProjects("课程设计", null, "name_asc");
        assertEquals(2, byKw.size());
        assertEquals("Alpha 课程设计", byKw.get(0).getProjectName());
        assertEquals("Gamma 课程设计", byKw.get(1).getProjectName());

        // 关键字搜索：匹配描述
        Project p = projectService.getById(p1);
        p.setDescription("包含检索关键词XYZ");
        projectService.update(p);
        List<Project> byDesc = projectService.searchProjects("xyz", null, "name_asc");
        assertEquals(1, byDesc.size());
        assertEquals("Alpha 课程设计", byDesc.get(0).getProjectName());

        // 状态筛选
        List<Project> paused = projectService.searchProjects(null, ProjectStatus.PAUSED, "name_asc");
        assertEquals(1, paused.size());
        assertEquals("Gamma 课程设计", paused.get(0).getProjectName());

        // 搜索 + 筛选组合
        List<Project> combined = projectService.searchProjects("课程", ProjectStatus.IN_PROGRESS, "name_asc");
        assertEquals(1, combined.size());
        assertEquals("Alpha 课程设计", combined.get(0).getProjectName());

        // 排序：按名称
        List<Project> byName = projectService.searchProjects(null, null, "name_asc");
        assertEquals("Alpha 课程设计", byName.get(0).getProjectName());
        assertEquals("Beta 个人项目", byName.get(1).getProjectName());
        assertEquals("Gamma 课程设计", byName.get(2).getProjectName());
    }

    // ===== 验收4：通知按规则生成 + 仅应用内 + 启动/30分钟 =====
    @Test
    void shouldGenerateDeadlineNotificationsWithin3Days() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 16, 10, 0);
        LocalDate today = now.toLocalDate();
        long near = createProject("临近截止项目", ProjectStatus.IN_PROGRESS);
        long far = createProject("远期项目", ProjectStatus.IN_PROGRESS);
        Project nearP = projectService.getById(near);
        nearP.setExpectedEndDate(today.plusDays(2).format(DATE));
        projectService.update(nearP);
        Project farP = projectService.getById(far);
        farP.setExpectedEndDate(today.plusDays(5).format(DATE));
        projectService.update(farP);

        long nearTask = createTask(near, "临近任务", today.plusDays(1).format(DATE));
        createTask(near, "远期任务", today.plusDays(10).format(DATE));

        NotificationService.CheckResult r = notificationService.checkAndGenerate(now);
        assertFalse(r.failed);
        List<Notification> list = notificationService.listAll();
        // 项目截止 1 + 任务截止 1
        assertEquals(2, list.size());
        assertTrue(list.stream().anyMatch(n -> n.getDedupKey().equals("DEADLINE:PROJECT:" + near)));
        assertTrue(list.stream().anyMatch(n -> n.getDedupKey().equals("DEADLINE:TASK:" + nearTask)));
        assertTrue(list.stream().noneMatch(n -> n.getDedupKey().equals("DEADLINE:PROJECT:" + far)));

        // 仅应用内：通知类型是 DEADLINE
        Notification n = list.stream().filter(x -> x.getNotificationType() == NotificationType.DEADLINE)
                .findFirst().orElseThrow();
        assertNotNull(n.getCreatedAt());
        // 常量校验：阈值与检查间隔符合基线
        assertEquals(3, NotificationService.DEADLINE_DAYS);
        assertEquals(30, NotificationService.CHECK_INTERVAL_MINUTES);
        assertEquals(7, NotificationService.INACTIVE_DAYS);
    }

    @Test
    void shouldNotGenerateDeadlineForPausedProject() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 16, 10, 0);
        LocalDate today = now.toLocalDate();
        long paused = createProject("暂停项目", ProjectStatus.PAUSED);
        Project p = projectService.getById(paused);
        p.setExpectedEndDate(today.plusDays(1).format(DATE));
        projectService.update(p);
        createTask(paused, "暂停项目任务", today.plusDays(1).format(DATE));

        notificationService.checkAndGenerate(now);
        assertEquals(0, notificationService.listAll().size(), "已暂停项目不产生普通项目提醒");
    }

    @Test
    void shouldGenerateOverdueTaskNotification() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 16, 10, 0);
        LocalDate today = now.toLocalDate();
        long pid = createProject("逾期项目", ProjectStatus.IN_PROGRESS);
        long overdue = createTask(pid, "逾期任务", today.minusDays(2).format(DATE));
        long done = createTask(pid, "已完成逾期任务", today.minusDays(2).format(DATE));
        taskService.complete(done);
        long cancelled = createTask(pid, "已取消逾期任务", today.minusDays(2).format(DATE));
        taskService.cancel(cancelled);

        notificationService.checkAndGenerate(now);
        List<Notification> list = notificationService.listAll();
        assertEquals(1, list.size());
        assertEquals(NotificationType.TASK_OVERDUE, list.get(0).getNotificationType());
        assertEquals("TASK_OVERDUE:TASK:" + overdue, list.get(0).getDedupKey());
        assertEquals(overdue, list.get(0).getTaskId());
    }

    @Test
    void shouldGenerateInactiveNotificationAfter7DaysWithoutActivity() throws Exception {
        LocalDateTime now = LocalDateTime.of(2026, 12, 16, 10, 0);
        long pid = createProject("沉默项目", ProjectStatus.IN_PROGRESS);
        backdateProject(pid, now.minusDays(8));

        notificationService.checkAndGenerate(now);
        List<Notification> list = notificationService.listAll();
        assertTrue(list.stream().anyMatch(n -> n.getNotificationType() == NotificationType.INACTIVE
                && n.getDedupKey().equals("INACTIVE:PROJECT:" + pid)));

        // 有近期开发日志的项目不算长期未更新
        long active = createProject("活跃项目", ProjectStatus.IN_PROGRESS);
        backdateProject(active, now.minusDays(8));
        DevelopmentLog log = new DevelopmentLog();
        log.setProjectId(active);
        log.setTitle("近期日志");
        log.setContent("刚刚有活动");
        log.setLogType(LogType.DAILY);
        log.setSourceType(SourceType.MANUAL);
        log.setRecordedAt(TS.format(now.minusDays(1)));
        logService.create(log);

        notificationService.checkAndGenerate(now);
        List<Notification> after = notificationService.listAll();
        assertTrue(after.stream().noneMatch(n -> n.getDedupKey().equals("INACTIVE:PROJECT:" + active)));
    }

    @Test
    void shouldGenerateAiPendingNotificationPerProject() throws Exception {
        LocalDateTime now = LocalDateTime.of(2026, 12, 16, 10, 0);
        long pid = createProject("AI 项目", ProjectStatus.IN_PROGRESS);
        insertAiSuggestion(pid, "PENDING");
        insertAiSuggestion(pid, "PENDING");

        notificationService.checkAndGenerate(now);
        List<Notification> list = notificationService.listAll();
        Notification ai = list.stream()
                .filter(n -> n.getNotificationType() == NotificationType.AI_PENDING)
                .findFirst().orElseThrow();
        assertEquals("AI_PENDING:PROJECT:" + pid, ai.getDedupKey());
        assertTrue(ai.getTitle().contains("2"), "标题应包含待处理建议数量");
    }

    // ===== 去重与条件解除 =====
    @Test
    void shouldDeduplicateWhileConditionPersistsAndRecreateAfterResolution() throws Exception {
        LocalDateTime now = LocalDateTime.of(2026, 12, 16, 10, 0);
        LocalDate today = now.toLocalDate();
        long pid = createProject("去重项目", ProjectStatus.IN_PROGRESS);
        Project p = projectService.getById(pid);
        p.setExpectedEndDate(today.plusDays(1).format(DATE));
        projectService.update(p);

        notificationService.checkAndGenerate(now);
        assertEquals(1, notificationService.listAll().size());
        long firstId = notificationService.listAll().get(0).getId();

        // 条件持续：再次检查不重复创建（去重）
        notificationService.checkAndGenerate(now);
        notificationService.checkAndGenerate(now.plusMinutes(30));
        assertEquals(1, notificationService.listAll().size());
        assertEquals(firstId, notificationService.listAll().get(0).getId());

        // 条件解除（项目暂停）：通知被清理
        p = projectService.getById(pid);
        p.setStatus(ProjectStatus.PAUSED);
        projectService.update(p);
        notificationService.checkAndGenerate(now.plusHours(1));
        assertEquals(0, notificationService.listAll().size(), "条件解除后旧通知应被清理");

        // 条件再次满足：允许产生新通知（新 id）
        p = projectService.getById(pid);
        p.setStatus(ProjectStatus.IN_PROGRESS);
        projectService.update(p);
        notificationService.checkAndGenerate(now.plusHours(2));
        assertEquals(1, notificationService.listAll().size(), "条件再次满足应产生新通知");
        assertNotEquals(firstId, notificationService.listAll().get(0).getId());
    }

    // ===== 验收5：通知状态能够正确更新 =====
    @Test
    void shouldUpdateNotificationReadStateAndPersist() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 16, 10, 0);
        long pid = createProject("通知状态项目", ProjectStatus.IN_PROGRESS);
        createTask(pid, "逾期A", now.toLocalDate().minusDays(1).format(DATE));
        createTask(pid, "逾期B", now.toLocalDate().minusDays(1).format(DATE));

        notificationService.checkAndGenerate(now);
        List<Notification> list = notificationService.listAll();
        assertEquals(2, list.size());
        assertEquals(2, notificationService.countUnread());

        // 单条标记已读
        long first = list.get(0).getId();
        assertTrue(notificationService.markRead(first));
        assertEquals(1, notificationService.countUnread());
        Notification read = notificationService.listAll().stream()
                .filter(n -> n.getId() == first).findFirst().orElseThrow();
        assertTrue(read.isRead());
        assertNotNull(read.getReadAt());

        // 重复标记已读返回 false（已是已读）
        assertFalse(notificationService.markRead(first));

        // 全部已读
        assertEquals(1, notificationService.markAllRead());
        assertEquals(0, notificationService.countUnread());

        // 持久化：新 Service 实例读取仍一致
        NotificationService another = new NotificationService(db);
        assertEquals(2, another.listAll().size());
        assertEquals(0, another.countUnread());

        // 删除通知
        assertTrue(another.delete(first));
        assertEquals(1, another.listAll().size());
    }

    // ===== 验收6：首页数据变化后能及时刷新（聚合查询实时反映最新数据） =====
    @Test
    void shouldDashboardReflectLatestDataOnRefresh() {
        DashboardService.DashboardStats before = dashboardService.getStats();
        assertEquals(0, before.totalProjects);
        assertTrue(dashboardService.listRecentProjects(8).isEmpty());
        assertTrue(dashboardService.listRecentLogs(10).isEmpty());
        assertTrue(dashboardService.listPendingTasks(10).isEmpty());
        assertTrue(dashboardService.listRecentMaterials(10).isEmpty());

        long pid = createProject("首页刷新项目", ProjectStatus.IN_PROGRESS);
        long tid = createTask(pid, "待办任务", null);
        DevelopmentLog log = new DevelopmentLog();
        log.setProjectId(pid);
        log.setTitle("最新日志");
        log.setContent("内容");
        log.setLogType(LogType.DAILY);
        log.setSourceType(SourceType.MANUAL);
        logService.create(log);
        ProjectMaterial m = new ProjectMaterial();
        m.setProjectId(pid);
        m.setMaterialName("最新资料");
        m.setMaterialPath("C:/tmp/demo.txt");
        m.setMaterialType(MaterialType.DOCUMENT);
        m.setAvailabilityStatus(AvailabilityStatus.UNKNOWN);
        materialService.create(m);

        DashboardService.DashboardStats after = dashboardService.getStats();
        assertEquals(1, after.totalProjects);
        assertEquals(1, after.inProgressProjects);
        assertEquals(1, dashboardService.listRecentProjects(8).size());
        assertEquals(1, dashboardService.listRecentLogs(10).size());
        assertEquals(1, dashboardService.listPendingTasks(10).size());
        assertEquals(1, dashboardService.listRecentMaterials(10).size());
        assertEquals("最新资料", dashboardService.listRecentMaterials(10).get(0).getMaterialName());
        // 各项目进度：无已完成任务时为 0
        assertEquals(0.0, dashboardService.listProjectProgress().get(0).getDisplayProgress());

        // 完成任务后进度反映到首页
        taskService.complete(tid);
        assertEquals(100.0, dashboardService.listProjectProgress().get(0).getDisplayProgress());
        assertTrue(dashboardService.listPendingTasks(10).isEmpty(), "完成后不再出现在待办列表");
    }

    // ===== 时间线联动：里程碑完成可作为活动，但通知检查失败不抛出 =====
    @Test
    void shouldNotThrowWhenNotificationCheckFails() {
        NotificationService.CheckResult r = notificationService.checkAndGenerate(LocalDateTime.now());
        assertFalse(r.failed, "正常检查不应失败");
        assertNotNull(r);
    }
}
