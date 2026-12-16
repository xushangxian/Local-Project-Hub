package com.localprojecthub;

import com.localprojecthub.ai.AIFileRef;
import com.localprojecthub.ai.AIProviderConfig;
import com.localprojecthub.ai.ApiKeyStore;
import com.localprojecthub.ai.InMemoryApiKeyStore;
import com.localprojecthub.ai.LocalRulesProvider;
import com.localprojecthub.ai.ManualPasteProvider;
import com.localprojecthub.ai.OnlineApiProvider;
import com.localprojecthub.dao.AppSettingDao;
import com.localprojecthub.dao.ProjectDao;
import com.localprojecthub.database.DatabaseManager;
import com.localprojecthub.exception.AIException;
import com.localprojecthub.exception.DatabaseException;
import com.localprojecthub.model.BackupInfo;
import com.localprojecthub.model.Milestone;
import com.localprojecthub.model.Project;
import com.localprojecthub.model.Task;
import com.localprojecthub.model.TimelineEvent;
import com.localprojecthub.model.enums.MilestoneStatus;
import com.localprojecthub.model.enums.Priority;
import com.localprojecthub.model.enums.ProgressMode;
import com.localprojecthub.model.enums.ProjectStatus;
import com.localprojecthub.model.enums.SuggestionType;
import com.localprojecthub.model.enums.TaskStatus;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 第八阶段系统质量测试：跨模块集成、异常场景、重启持久化、Windows 路径兼容、
 * AI 双模式、备份恢复回归。
 *
 * <p>对应 SRS 第 7 章验收测试概要（TC-001~TC-010）与开发实施计划阶段 8 的
 * 单元测试/数据库测试/业务流程集成/异常场景/备份恢复/AI 双模式/Windows 路径兼容要求。</p>
 */
class SystemQualityPhase8Test extends DatabaseTestBase {

    private com.localprojecthub.service.ProjectService projects() {
        return new com.localprojecthub.service.ProjectService(db);
    }

    private com.localprojecthub.service.TaskService tasks() {
        return new com.localprojecthub.service.TaskService(db);
    }

    private long project(String name, ProjectStatus status) {
        Project p = new Project();
        p.setProjectName(name);
        p.setDescription("集成测试描述");
        p.setStatus(status);
        p.setProgressMode(ProgressMode.AUTO);
        return projects().create(p);
    }

    private long task(long pid, String title, TaskStatus status) {
        Task t = new Task();
        t.setProjectId(pid);
        t.setTitle(title);
        t.setStatus(status);
        t.setPriority(Priority.MEDIUM);
        return tasks().create(t);
    }

    // ===== TC-001/002：项目创建（Java 项目 + 历史项目日期不完整） =====
    @Test
    void tc001002CreateJavaAndHistoricalProject() throws Exception {
        var ps = projects();
        Project java = new Project();
        java.setProjectName("Java 工具项目");
        java.setStatus(ProjectStatus.IN_PROGRESS);
        java.setProgressMode(ProgressMode.AUTO);
        java.setStartDate("2026-01-01");
        java.setExpectedEndDate("2026-06-01");
        long id1 = ps.create(java);

        Project historical = new Project();
        historical.setProjectName("历史项目（日期不完整）");
        historical.setStatus(ProjectStatus.COMPLETED);
        historical.setProgressMode(ProgressMode.MANUAL);
        long id2 = ps.create(historical);

        assertTrue(id1 > 0 && id2 > 0);
        assertNotNull(ps.getById(id1));
        assertNull(ps.getById(id2).getStartDate(), "历史项目允许日期不完整");
    }

    // ===== TC-005 + 业务流程集成：项目→任务→完成→自动进度→时间线→首页统计 =====
    @Test
    void coreBusinessFlowIntegration() throws Exception {
        var ps = projects();
        var ts = tasks();
        var progress = new com.localprojecthub.service.ProgressService(db);
        var timeline = new com.localprojecthub.service.TimelineService(db);
        var dashboard = new com.localprojecthub.service.DashboardService(db);

        long pid = project("端到端项目", ProjectStatus.IN_PROGRESS);
        long t1 = task(pid, "任务A", TaskStatus.TODO);
        long t2 = task(pid, "任务B", TaskStatus.TODO);

        // 等权进度：0/2 = 0%
        assertEquals(0.0, progress.calculateAutoProgress(pid), 0.0001);
        // 完成一个任务 → 50%（进度为 0–100 的精确值）
        assertTrue(ts.complete(t1));
        assertEquals(50.0, progress.calculateAutoProgress(pid), 0.0001);
        assertTrue(ts.complete(t2));
        assertEquals(100.0, progress.calculateAutoProgress(pid), 0.0001);

        // 里程碑完成必须手动确认，任务全完成只提示检查阶段成果
        var ms = new com.localprojecthub.service.MilestoneService(db);
        Milestone m = new Milestone();
        m.setProjectId(pid);
        m.setMilestoneName("阶段里程碑");
        long mid = ms.create(m);
        ms.setTasks(mid, List.of(t1, t2));
        assertTrue(ms.isStageReady(mid), "任务全完成应标志阶段可检查");
        assertEquals(MilestoneStatus.PENDING, ms.getById(mid).getStatus(), "里程碑不得自动完成");
        assertTrue(ms.complete(mid));

        // 时间线含任务完成事件
        List<TimelineEvent> events = timeline.build(pid);
        assertTrue(events.stream().anyMatch(e -> e.getSource() == TimelineEvent.Source.TASK_COMPLETED));

        // 首页统计与数据库一致
        var stats = dashboard.getStats();
        assertTrue(stats.totalProjects >= 1);
        assertTrue(stats.inProgressProjects >= 1);
    }

    // ===== 异常场景：重复删除、恢复、非法状态流转不崩溃且有明确反馈 =====
    @Test
    void exceptionScenariosHandledGracefully() throws Exception {
        long pid = project("异常场景项目", ProjectStatus.IN_PROGRESS);
        long tid = task(pid, "任务", TaskStatus.TODO);

        // 逻辑删除后可恢复；重复删除返回 false 而非抛异常
        assertTrue(tasks().delete(tid));
        assertFalse(tasks().delete(tid));
        assertTrue(tasks().restore(tid));
        assertNotNull(tasks().getById(tid));

        // 完成任务为幂等操作：重复调用保持 COMPLETED 且不破坏数据
        assertTrue(tasks().complete(tid));
        assertTrue(tasks().complete(tid));
        assertEquals(TaskStatus.COMPLETED, tasks().getById(tid).getStatus());

        // 里程碑不能完成未关联任务且任务未完成的阶段（信号由 isStageReady 给出）
        var ms = new com.localprojecthub.service.MilestoneService(db);
        Milestone m = new Milestone();
        m.setProjectId(pid);
        m.setMilestoneName("未完成阶段");
        long mid = ms.create(m);
        long t2 = task(pid, "未完成任务", TaskStatus.TODO);
        ms.setTasks(mid, List.of(t2));
        assertFalse(ms.isStageReady(mid));
    }

    // ===== 关闭重启持久化：重新初始化同一数据库文件后数据完整 =====
    @Test
    void dataIntegrityAcrossRestart() throws Exception {
        long pid = project("持久化项目", ProjectStatus.IN_PROGRESS);
        long tid = task(pid, "持久化任务", TaskStatus.TODO);
        tasks().complete(tid);
        Path dbFile = db.getDatabasePath();

        // 模拟应用关闭：重置单例
        resetManagerViaReflection();
        // 模拟重启：重新初始化到同一路径
        DatabaseManager restarted = DatabaseManager.getInstance();
        restarted.initialize(dbFile);

        var ps2 = new com.localprojecthub.service.ProjectService(restarted);
        var ts2 = new com.localprojecthub.service.TaskService(restarted);
        assertNotNull(ps2.getById(pid));
        assertEquals(TaskStatus.COMPLETED, ts2.getById(tid).getStatus());
        // 完整性校验通过
        assertDoesNotThrow(() -> restarted.validateIntegrity(restarted.getConnection()));
    }

    // ===== Windows 路径兼容性：中文 + 空格 + 特殊字符路径下可正常建库读写 =====
    @Test
    void windowsPathCompatibility() throws Exception {
        Path complex = tempDir.resolve("中文 目录 & 数据 (v1)");
        Files.createDirectories(complex);
        Path dbFile = complex.resolve("本地 项目 #1.db");

        resetManagerViaReflection();
        DatabaseManager local = DatabaseManager.getInstance();
        assertDoesNotThrow(() -> local.initialize(dbFile));
        assertTrue(Files.exists(dbFile), "中文空格特殊字符路径下数据库应成功创建");

        var ps = new com.localprojecthub.service.ProjectService(local);
        long pid = projectVia(ps, "中文项目 名称");
        assertNotNull(ps.getById(pid));
        assertEquals("中文项目 名称", ps.getById(pid).getProjectName());
    }

    private long projectVia(com.localprojecthub.service.ProjectService ps, String name) {
        Project p = new Project();
        p.setProjectName(name);
        p.setStatus(ProjectStatus.IN_PROGRESS);
        p.setProgressMode(ProgressMode.AUTO);
        return ps.create(p);
    }

    // ===== AI 离线双模式：手动粘贴 + 本地规则，无需 API Key =====
    @Test
    void aiOfflineModesWork() throws Exception {
        ManualPasteProvider manual = new ManualPasteProvider();
        assertTrue(manual.isAvailable());
        assertFalse(manual.requiresApiKey());
        assertEquals("粘贴内容", manual.generate("粘贴内容", List.of()));

        LocalRulesProvider local = new LocalRulesProvider();
        assertTrue(local.isAvailable(), "本地规则模式应恒可用");
        assertFalse(local.requiresApiKey());
        String out = local.generate("分析", List.of());
        assertNotNull(out);
        assertFalse(out.isBlank());

        // 手动粘贴带附件
        AIFileRef f = new AIFileRef("中文 文件.md", "中文 文件.md", "md", 10, "附件内容");
        assertTrue(manual.generate("对话", List.of(f)).contains("附件内容"));
    }

    // ===== AI 在线模式：无 Key 明确失败，Key 存在时 Provider 可用且不入库 =====
    @Test
    void aiOnlineModeWithAndWithoutKey() throws Exception {
        ApiKeyStore store = new InMemoryApiKeyStore();
        AIProviderConfig cfg = new AIProviderConfig();
        cfg.setProviderId("openai");
        OnlineApiProvider online = new OnlineApiProvider(cfg, store);
        assertFalse(online.isAvailable());
        AIException ex = assertThrows(AIException.class, () -> online.generate("hello", List.of()));
        assertTrue(ex.getMessage().contains("API Key"));

        // 保存 Key 后 Provider 变为可用（不真正发起网络请求）
        store.save("openai", "sk-test-secret");
        assertTrue(online.isAvailable());

        // Key 不入数据库
        AppSettingDao settingDao = new AppSettingDao(db);
        var assistant = new com.localprojecthub.service.AIAssistantService(db, settingDao, store);
        assistant.saveApiKey("openai", "sk-another-secret");
        String allSettings = scalar("SELECT group_concat(setting_value) FROM app_settings");
        assertFalse(allSettings != null && allSettings.contains("sk-another-secret"));
    }

    // ===== 备份恢复回归：备份→新增数据→恢复→数据回滚且备份目录外文件不受影响 =====
    @Test
    void backupRestoreRegression() throws Exception {
        var settingDao = new AppSettingDao(db);
        Path backupDir = tempDir.resolve("中文 备份目录");
        Files.createDirectories(backupDir);
        var backupService = new com.localprojecthub.service.BackupService(db, settingDao, backupDir);
        var ps = projects();

        long keep = project("备份前项目", ProjectStatus.IN_PROGRESS);
        var r = backupService.createBackup(false, "回归基线");
        assertTrue(r.created);
        String backupName = r.info.getFileName();

        project("备份后项目", ProjectStatus.IN_PROGRESS);
        assertEquals(2, countRows("projects"));

        // 备份目录外的资料文件
        Path external = tempDir.resolve("外部 中文资料.md");
        Files.writeString(external, "外部资料内容");

        backupService.restore(backupName, true);

        assertNotNull(ps.getById(keep), "备份前项目应保留");
        assertEquals(1, countActiveProjects(), "备份后项目应回滚");
        assertTrue(Files.exists(external), "恢复不得触碰备份目录外文件");
    }

    private long countActiveProjects() throws Exception {
        try (var c = db.getConnection();
             var s = c.createStatement();
             var rs = s.executeQuery("SELECT COUNT(*) FROM projects WHERE is_deleted=0")) {
            return rs.next() ? rs.getLong(1) : 0;
        }
    }

    // ===== 数据库健壮性：完整性校验 + user_version 可读 =====
    @Test
    void databaseRobustness() throws Exception {
        assertDoesNotThrow(() -> db.validateIntegrity(db.getConnection()));
        int version = DatabaseManager.readUserVersion(db.getDatabasePath());
        assertTrue(version >= 1, "数据库 user_version 应 >= 1，实际=" + version);
        assertNotNull(new ProjectDao(db).findAll());
    }
}
