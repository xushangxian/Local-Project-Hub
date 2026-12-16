package com.localprojecthub;

import com.localprojecthub.exception.AppException;
import com.localprojecthub.model.DevelopmentLog;
import com.localprojecthub.model.DevelopmentLogVersion;
import com.localprojecthub.model.Milestone;
import com.localprojecthub.model.Project;
import com.localprojecthub.model.ProjectMaterial;
import com.localprojecthub.model.Task;
import com.localprojecthub.model.TechnicalDecision;
import com.localprojecthub.model.TimelineEvent;
import com.localprojecthub.model.enums.AvailabilityStatus;
import com.localprojecthub.model.enums.LogType;
import com.localprojecthub.model.enums.MaterialType;
import com.localprojecthub.model.enums.MilestoneStatus;
import com.localprojecthub.model.enums.Priority;
import com.localprojecthub.model.enums.ProgressMode;
import com.localprojecthub.model.enums.ProjectStatus;
import com.localprojecthub.model.enums.SourceType;
import com.localprojecthub.model.enums.TaskStatus;
import com.localprojecthub.service.DevelopmentLogService;
import com.localprojecthub.service.MilestoneService;
import com.localprojecthub.service.ProjectMaterialService;
import com.localprojecthub.service.ProjectService;
import com.localprojecthub.service.TaskService;
import com.localprojecthub.service.TechnicalDecisionService;
import com.localprojecthub.service.TimelineService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 阶段四业务测试：开发日志、时间线、技术决策与资料管理
 * （开发实施计划阶段 4 的 8 条验收标准）。
 */
class DevelopmentRecordsPhase4Test extends DatabaseTestBase {

    private ProjectService projectService;
    private TaskService taskService;
    private MilestoneService milestoneService;
    private DevelopmentLogService logService;
    private TimelineService timelineService;
    private TechnicalDecisionService decisionService;
    private ProjectMaterialService materialService;

    @BeforeEach
    void setUpServices() {
        projectService = new ProjectService(db);
        taskService = new TaskService(db);
        milestoneService = new MilestoneService(db);
        logService = new DevelopmentLogService(db);
        timelineService = new TimelineService(db);
        decisionService = new TechnicalDecisionService(db);
        materialService = new ProjectMaterialService(db);
    }

    private long createProject(String name) {
        Project p = new Project();
        p.setProjectName(name);
        p.setStatus(ProjectStatus.IN_PROGRESS);
        p.setProgressMode(ProgressMode.AUTO);
        return projectService.create(p);
    }

    private long createTask(long pid, String title) {
        Task t = new Task();
        t.setProjectId(pid);
        t.setTitle(title);
        t.setStatus(TaskStatus.TODO);
        t.setPriority(Priority.MEDIUM);
        return taskService.create(t);
    }

    private DevelopmentLog newLog(long pid, String title, String content) {
        DevelopmentLog l = new DevelopmentLog();
        l.setProjectId(pid);
        l.setTitle(title);
        l.setContent(content);
        l.setLogType(LogType.DAILY);
        l.setSourceType(SourceType.MANUAL);
        l.setRecordedAt(DevelopmentLogDao_forTest_now());
        return l;
    }

    private String DevelopmentLogDao_forTest_now() {
        return java.time.format.DateTimeFormatter.ISO_LOCAL_DATE_TIME.format(java.time.LocalDateTime.now());
    }

    // ===== 验收1：可以创建和查看开发日志 =====
    @Test
    void shouldCreateAndViewLog() {
        long pid = createProject("日志项目");
        DevelopmentLog l = newLog(pid, "第一天", "搭建了工程骨架");
        long id = logService.create(l);
        assertTrue(id > 0);
        assertEquals("第一天", logService.getById(id).getTitle());
        assertEquals("搭建了工程骨架", logService.getById(id).getContent());
        assertEquals(1, logService.listByProject(pid).size());
        assertEquals(LogType.DAILY, logService.getById(id).getLogType());
    }

    @Test
    void shouldRejectBlankLogFields() {
        long pid = createProject("校验项目");
        DevelopmentLog l = newLog(pid, "  ", "内容");
        assertThrows(AppException.class, () -> logService.create(l));
        DevelopmentLog l2 = newLog(pid, "标题", "  ");
        assertThrows(AppException.class, () -> logService.create(l2));
    }

    // ===== 验收2：日志可以关联对应任务 =====
    @Test
    void shouldLinkLogToTasks() {
        long pid = createProject("关联项目");
        long t1 = createTask(pid, "任务A");
        long t2 = createTask(pid, "任务B");
        DevelopmentLog l = newLog(pid, "进度日志", "完成了部分任务");
        l.setPendingTaskIds(List.of(t1, t2));
        long id = logService.create(l);
        assertEquals(2, logService.taskIdsOf(id).size());
        assertTrue(logService.taskIdsOf(id).contains(t1));
        assertTrue(logService.taskIdsOf(id).contains(t2));
    }

    @Test
    void shouldReplaceLogTaskLinksAndRejectCrossProject() {
        long p1 = createProject("项目1");
        long p2 = createProject("项目2");
        long t1 = createTask(p1, "任务1");
        long foreign = createTask(p2, "外部任务");
        DevelopmentLog l = newLog(p1, "日志", "内容");
        l.setPendingTaskIds(List.of(t1));
        long id = logService.create(l);

        // 替换为外部项目任务应被拒绝
        assertThrows(AppException.class, () -> logService.setTasks(id, List.of(foreign)));
        // 替换为本项目的另一个任务成功
        long t1b = createTask(p1, "任务1B");
        logService.setTasks(id, List.of(t1b));
        assertEquals(List.of(t1b), logService.taskIdsOf(id));
    }

    // ===== 验收3：历史版本不因删除/恢复丢失 =====
    @Test
    void shouldArchiveHistoryOnUpdate() {
        long pid = createProject("版本项目");
        DevelopmentLog l = newLog(pid, "初稿", "原始内容");
        long id = logService.create(l);
        assertEquals(0, logService.versionsOf(id).size(), "新建不产生历史版本");

        DevelopmentLog updated = logService.getById(id);
        updated.setContent("第一次正式修改");
        assertTrue(logService.update(updated));
        List<DevelopmentLogVersion> v1 = logService.versionsOf(id);
        assertEquals(1, v1.size());
        assertEquals(1, v1.get(0).getVersionNo());
        assertEquals("原始内容", v1.get(0).getContent());

        DevelopmentLog updated2 = logService.getById(id);
        updated2.setContent("第二次正式修改");
        logService.update(updated2);
        List<DevelopmentLogVersion> v2 = logService.versionsOf(id);
        assertEquals(2, v2.size());
        assertEquals(2, v2.get(1).getVersionNo());
        assertEquals("第一次正式修改", v2.get(1).getContent());
        assertEquals("第二次正式修改", logService.getById(id).getContent());
    }

    @Test
    void shouldKeepVersionsAfterDeleteAndRestore() throws Exception {
        long pid = createProject("删恢复项目");
        DevelopmentLog l = newLog(pid, "日志", "内容v0");
        long id = logService.create(l);
        DevelopmentLog u = logService.getById(id);
        u.setContent("内容v1");
        logService.update(u);
        assertEquals(1, logService.versionsOf(id).size());

        assertTrue(logService.delete(id));
        assertEquals(1, logService.versionsOf(id).size(), "删除不清除历史版本");
        assertThrows(AppException.class, () -> logService.getById(id), "删除后不可见");

        assertTrue(logService.restore(id));
        assertEquals(1, logService.versionsOf(id).size(), "恢复不清除历史版本");
        assertEquals("内容v1", logService.getById(id).getContent());
    }

    // ===== 验收4：重要项目事件能够在时间线中展示 =====
    @Test
    void shouldAggregateTimelineEvents() {
        long pid = createProject("时间线项目");
        long t1 = createTask(pid, "已完成任务");
        taskService.complete(t1);

        Milestone m = new Milestone();
        m.setProjectId(pid);
        m.setMilestoneName("阶段一");
        m.setStatus(MilestoneStatus.PENDING);
        long mid = milestoneService.create(m);
        milestoneService.complete(mid);

        logService.create(newLog(pid, "日志事件", "日志内容"));

        TechnicalDecision d = new TechnicalDecision();
        d.setProjectId(pid);
        d.setTitle("选型决策");
        d.setFinalDecision("采用 JavaFX");
        d.setDecisionReason("生态成熟");
        decisionService.create(d);

        List<TimelineEvent> events = timelineService.build(pid);
        // 项目创建 + 任务完成 + 里程碑完成 + 日志 + 决策 = 5 类事件
        long created = events.stream().filter(e -> e.getSource() == TimelineEvent.Source.PROJECT_CREATED).count();
        long taskDone = events.stream().filter(e -> e.getSource() == TimelineEvent.Source.TASK_COMPLETED).count();
        long mileDone = events.stream().filter(e -> e.getSource() == TimelineEvent.Source.MILESTONE_COMPLETED).count();
        long devLog = events.stream().filter(e -> e.getSource() == TimelineEvent.Source.DEV_LOG).count();
        long decision = events.stream().filter(e -> e.getSource() == TimelineEvent.Source.TECH_DECISION).count();
        assertEquals(1, created);
        assertEquals(1, taskDone);
        assertEquals(1, mileDone);
        assertEquals(1, devLog);
        assertEquals(1, decision);
        assertEquals(5, events.size());
        // 时间线按时间倒序
        for (int i = 1; i < events.size(); i++) {
            assertTrue(events.get(i - 1).getEventTime().compareTo(events.get(i).getEventTime()) >= 0);
        }
    }

    // ===== 验收5：技术决策能够保存选型原因和最终结论 =====
    @Test
    void shouldSaveTechnicalDecisionReasonAndConclusion() {
        long pid = createProject("决策项目");
        TechnicalDecision d = new TechnicalDecision();
        d.setProjectId(pid);
        d.setTitle("数据库选型");
        d.setBackground("本地单机应用");
        d.setProblemDescription("需要免安装的本地存储");
        d.setCandidateSolutions("SQLite / H2 / 纯文件");
        d.setAdvantages("零配置、单文件");
        d.setDisadvantages("并发能力有限");
        d.setFinalDecision("采用 SQLite");
        d.setDecisionReason("部署简单且满足单机场景");
        long id = decisionService.create(d);

        TechnicalDecision saved = decisionService.getById(id);
        assertEquals("采用 SQLite", saved.getFinalDecision());
        assertEquals("部署简单且满足单机场景", saved.getDecisionReason());
        assertEquals("SQLite / H2 / 纯文件", saved.getCandidateSolutions());
        assertEquals(1, decisionService.listByProject(pid).size());
    }

    @Test
    void shouldRejectDecisionWithoutConclusion() {
        long pid = createProject("决策校验项目");
        TechnicalDecision d = new TechnicalDecision();
        d.setProjectId(pid);
        d.setTitle("无结论决策");
        assertThrows(AppException.class, () -> decisionService.create(d));
    }

    // ===== 验收6/7：资料记录保存路径、路径校验 =====
    @Test
    void shouldSaveMaterialPathAndCheckAvailability() throws Exception {
        long pid = createProject("资料项目");
        Path realFile = Files.createTempFile(tempDir, "材料", ".txt");
        Files.writeString(realFile, "hello");

        ProjectMaterial m = new ProjectMaterial();
        m.setProjectId(pid);
        m.setMaterialName("说明文档");
        m.setMaterialPath(realFile.toString());
        m.setMaterialType(MaterialType.DOCUMENT);
        m.setDescription("测试用文档");
        long id = materialService.create(m);

        assertEquals(realFile.toString(), materialService.getById(id).getMaterialPath());
        assertEquals(MaterialType.DOCUMENT, materialService.getById(id).getMaterialType());
        assertEquals(AvailabilityStatus.UNKNOWN, materialService.getById(id).getAvailabilityStatus());
        assertEquals(AvailabilityStatus.AVAILABLE, materialService.checkPath(id));
        assertEquals(AvailabilityStatus.AVAILABLE, materialService.getById(id).getAvailabilityStatus());
    }

    @Test
    void shouldMarkMissingPathWithoutDeletingRecord() throws Exception {
        long pid = createProject("失效资料项目");
        ProjectMaterial m = new ProjectMaterial();
        m.setProjectId(pid);
        m.setMaterialName("已移动文件");
        m.setMaterialPath(tempDir.resolve("不存在的文件.txt").toString());
        m.setMaterialType(MaterialType.OTHER);
        long id = materialService.create(m);

        assertEquals(AvailabilityStatus.MISSING, materialService.checkPath(id));
        assertEquals(1, materialService.listByProject(pid).size(), "路径失效不删除资料记录");
        assertThrows(AppException.class, () -> materialService.open(id), "打开失效资料应给出明确提示");
    }

    // ===== 验收8：删除资料记录不会删除原始文件 =====
    @Test
    void shouldNotDeleteOriginalFileWhenRemovingRecord() throws Exception {
        long pid = createProject("删记录项目");
        Path realFile = Files.createTempFile(tempDir, "保留", ".txt");
        Files.writeString(realFile, "请保留我");

        ProjectMaterial m = new ProjectMaterial();
        m.setProjectId(pid);
        m.setMaterialName("受保护资料");
        m.setMaterialPath(realFile.toString());
        m.setMaterialType(MaterialType.CODE);
        long id = materialService.create(m);

        assertTrue(materialService.delete(id));
        assertEquals(0, materialService.listByProject(pid).size());
        assertTrue(Files.exists(realFile), "删除资料记录绝不能删除原始文件");
        assertEquals("请保留我", Files.readString(realFile));
    }
}
