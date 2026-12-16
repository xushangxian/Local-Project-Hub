package com.localprojecthub;

import com.localprojecthub.exception.AppException;
import com.localprojecthub.model.Milestone;
import com.localprojecthub.model.Project;
import com.localprojecthub.model.Task;
import com.localprojecthub.model.enums.MilestoneStatus;
import com.localprojecthub.model.enums.Priority;
import com.localprojecthub.model.enums.ProgressMode;
import com.localprojecthub.model.enums.ProjectStatus;
import com.localprojecthub.model.enums.TaskStatus;
import com.localprojecthub.service.MilestoneService;
import com.localprojecthub.service.ProgressService;
import com.localprojecthub.service.ProjectService;
import com.localprojecthub.service.TaskService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** 阶段三业务测试：任务、里程碑与进度管理（开发实施计划阶段 3 验收标准）。 */
class TaskMilestonePhase3Test extends DatabaseTestBase {

    private ProjectService projectService;
    private TaskService taskService;
    private MilestoneService milestoneService;
    private ProgressService progressService;

    @BeforeEach
    void setUpServices() {
        projectService = new ProjectService(db);
        taskService = new TaskService(db);
        milestoneService = new MilestoneService(db);
        progressService = new ProgressService(db);
    }

    private long createProject() {
        Project p = new Project();
        p.setProjectName("阶段三项目");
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

    // ===== 验收：完整管理项目任务 =====
    @Test
    void shouldManageTaskLifecycle() {
        long pid = createProject();
        long t1 = createTask(pid, "任务1");
        assertEquals("任务1", taskService.getById(t1).getTitle());
        assertEquals(1, taskService.listByProject(pid).size());

        Task t = taskService.getById(t1);
        t.setTitle("任务1-改");
        t.setPriority(Priority.HIGH);
        assertTrue(taskService.update(t));
        assertEquals("任务1-改", taskService.getById(t1).getTitle());
        assertEquals(Priority.HIGH, taskService.getById(t1).getPriority());
    }

    @Test
    void shouldRejectBlankTaskTitleAndMissingProject() {
        Task t = new Task();
        t.setProjectId(1);
        t.setTitle("  ");
        t.setStatus(TaskStatus.TODO);
        t.setPriority(Priority.MEDIUM);
        assertThrows(AppException.class, () -> taskService.create(t));
    }

    // ===== 验收：完成任务后进度更新；取消/删除重算 =====
    @Test
    void shouldRecalculateProgressOnCompleteCancelDeleteRestore() throws Exception {
        long pid = createProject();
        long t1 = createTask(pid, "A");
        long t2 = createTask(pid, "B");
        // 2 个任务，0 完成 => 0%
        assertEquals(0.0, progressService.calculateAutoProgress(pid));

        // 完成 t1 => 50%
        assertTrue(taskService.complete(t1));
        assertEquals(50.0, progressService.calculateAutoProgress(pid));
        assertNotNull(taskService.getById(t1).getCompletedAt());

        // 取消 t2 => 有效任务只剩 t1(完成) => 100%
        assertTrue(taskService.cancel(t2));
        assertEquals(100.0, progressService.calculateAutoProgress(pid));

        // 重新打开 t2 => 有效 2，完成 1 => 50%
        Task t2obj = taskService.getById(t2);
        t2obj.setStatus(TaskStatus.TODO);
        taskService.update(t2obj);
        assertEquals(50.0, progressService.calculateAutoProgress(pid));

        // 逻辑删除 t1 => 有效只剩 t2(未完成) => 0%
        assertTrue(taskService.delete(t1));
        assertEquals(0.0, progressService.calculateAutoProgress(pid));

        // 恢复 t1(已完成) => 有效 2，完成 1 => 50%
        assertTrue(taskService.restore(t1));
        assertEquals(50.0, progressService.calculateAutoProgress(pid));
    }

    @Test
    void shouldNoEffectiveTasksWhenAllCancelled() {
        long pid = createProject();
        long t1 = createTask(pid, "A");
        taskService.cancel(t1);
        assertEquals(0.0, progressService.calculateAutoProgress(pid), "无有效任务时进度为 0");
    }

    // ===== 验收：手动进度模式不被自动计算覆盖 =====
    @Test
    void shouldNotOverrideManualProgress() throws Exception {
        long pid = createProject();
        Project p = projectService.getById(pid);
        p.setProgressMode(ProgressMode.MANUAL);
        p.setManualProgress(42.0);
        projectService.update(p);

        createTask(pid, "A");
        // 任务变化触发触发器更新 auto_progress，但 manual_progress 不受影响
        assertEquals(42.0, projectService.getById(pid).getManualProgress());
    }

    @Test
    void shouldSwitchProgressModeCorrectly() {
        long pid = createProject();
        long t1 = createTask(pid, "A");
        taskService.complete(t1);
        double auto = progressService.calculateAutoProgress(pid);
        assertEquals(100.0, auto);

        Project p = projectService.getById(pid);
        p.setProgressMode(ProgressMode.MANUAL);
        p.setManualProgress(70.0);
        projectService.update(p);
        Project switched = projectService.getById(pid);
        assertEquals(ProgressMode.MANUAL, switched.getProgressMode());
        assertEquals(70.0, switched.getManualProgress());
        assertEquals(100.0, switched.getAutoProgress(), "切模式不丢失自动进度值");
        assertEquals(70.0, switched.getDisplayProgress(), "手动模式下展示手动进度");
    }

    // ===== 里程碑：手动确认完成，任务全完成不自动完成 =====
    @Test
    void shouldNotAutoCompleteMilestoneWhenAllTasksDone() {
        long pid = createProject();
        long t1 = createTask(pid, "A");
        long t2 = createTask(pid, "B");
        Milestone m = new Milestone();
        m.setProjectId(pid);
        m.setMilestoneName("阶段一");
        m.setStatus(MilestoneStatus.PENDING);
        long mid = milestoneService.create(m);
        milestoneService.setTasks(mid, List.of(t1, t2));

        taskService.complete(t1);
        taskService.complete(t2);
        // 任务全完成 => stageReady=true，但里程碑仍是 PENDING
        assertTrue(milestoneService.isStageReady(mid));
        assertEquals(MilestoneStatus.PENDING, milestoneService.getById(mid).getStatus());
        assertTrue(milestoneService.getStats(mid).stageReady);

        // 用户手动确认
        assertTrue(milestoneService.complete(mid));
        assertEquals(MilestoneStatus.COMPLETED, milestoneService.getById(mid).getStatus());
        assertNotNull(milestoneService.getById(mid).getCompletedAt());
    }

    @Test
    void shouldExcludeCancelledAndDeletedTasksFromMilestoneStats() {
        long pid = createProject();
        long t1 = createTask(pid, "A");
        long t2 = createTask(pid, "B");
        Milestone m = new Milestone();
        m.setProjectId(pid);
        m.setMilestoneName("阶段统计");
        m.setStatus(MilestoneStatus.PENDING);
        long mid = milestoneService.create(m);
        milestoneService.setTasks(mid, List.of(t1, t2));
        taskService.complete(t1);
        taskService.cancel(t2);
        // t2 取消后不计入有效任务，有效总数=1，已完成=1 => ready
        MilestoneService.MilestoneStats stats = milestoneService.getStats(mid);
        assertEquals(1, stats.effectiveTotal);
        assertEquals(1, stats.effectiveDone);
        assertTrue(stats.stageReady);

        // 逻辑删除 t1 => 有效 0 => 不 ready
        taskService.delete(t1);
        assertEquals(0, milestoneService.getStats(mid).effectiveTotal);
        assertFalse(milestoneService.getStats(mid).stageReady);
    }

    // ===== 多对多关联去重 =====
    @Test
    void shouldDeduplicateTaskMilestoneLinks() throws Exception {
        long pid = createProject();
        long t1 = createTask(pid, "A");
        Milestone m = new Milestone();
        m.setProjectId(pid);
        m.setMilestoneName("去重");
        m.setStatus(MilestoneStatus.PENDING);
        long mid = milestoneService.create(m);
        assertTrue(milestoneService.linkTask(mid, t1));
        assertFalse(milestoneService.linkTask(mid, t1), "重复关联应被忽略");
        assertEquals(1, countRows("task_milestone_relations"));
    }

    @Test
    void shouldRejectCrossProjectLink() {
        long p1 = createProject();
        long p2 = createProject();
        long t1 = createTask(p1, "A");
        Milestone m = new Milestone();
        m.setProjectId(p2);
        m.setMilestoneName("跨项目里程碑");
        m.setStatus(MilestoneStatus.PENDING);
        long mid = milestoneService.create(m);
        assertThrows(AppException.class, () -> milestoneService.linkTask(mid, t1));
    }

    @Test
    void shouldDeleteMilestoneWithRelationsCleaned() throws Exception {
        long pid = createProject();
        long t1 = createTask(pid, "A");
        Milestone m = new Milestone();
        m.setProjectId(pid);
        m.setMilestoneName("待删里程碑");
        m.setStatus(MilestoneStatus.PENDING);
        long mid = milestoneService.create(m);
        milestoneService.linkTask(mid, t1);
        assertEquals(1, countRows("task_milestone_relations"));

        assertTrue(milestoneService.delete(mid));
        assertEquals(0, countRows("task_milestone_relations"), "删除里程碑应清理关联");
        assertEquals(0, countRows("milestones"));
        // 任务本身不受影响
        assertNotNull(taskService.getById(t1));
    }
}
