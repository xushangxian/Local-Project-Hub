package com.localprojecthub.service;

import com.localprojecthub.dao.AiSuggestionDao;
import com.localprojecthub.dao.DevelopmentLogDao;
import com.localprojecthub.dao.NotificationDao;
import com.localprojecthub.dao.ProjectDao;
import com.localprojecthub.dao.TaskDao;
import com.localprojecthub.database.DatabaseManager;
import com.localprojecthub.model.Notification;
import com.localprojecthub.model.Project;
import com.localprojecthub.model.Task;
import com.localprojecthub.model.enums.NotificationType;
import com.localprojecthub.model.enums.ProjectStatus;
import com.localprojecthub.model.enums.TaskStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 通知服务（数据库设计 2.10、4.15、SRS FR-NOTICE-001~007、DB-23）。
 *
 * <p>规则：仅应用内通知；启动时检查一次、运行期间每 30 分钟检查一次；
 * 四类通知：项目/任务临近截止（未来 3 天内）、任务逾期、长期未更新（连续 7 天
 * 无有效开发活动）、AI 建议待处理；已暂停与已删除项目不产生普通项目提醒。</p>
 *
 * <p>去重：dedup_key = 规则前缀 + 对象 id。同一 key 在条件持续期间只存在一条；
 * 条件解除时删除该 key 的通知，使条件再次满足时可产生新通知。</p>
 */
public class NotificationService extends BaseService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);
    private static final DateTimeFormatter TS = DateTimeFormatter.ISO_LOCAL_DATE_TIME;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ISO_LOCAL_DATE;

    /** 去重键前缀（对象 + 规则）。 */
    public static final String PREFIX_DEADLINE_PROJECT = "DEADLINE:PROJECT:";
    public static final String PREFIX_DEADLINE_TASK = "DEADLINE:TASK:";
    public static final String PREFIX_TASK_OVERDUE = "TASK_OVERDUE:TASK:";
    public static final String PREFIX_INACTIVE_PROJECT = "INACTIVE:PROJECT:";
    public static final String PREFIX_AI_PENDING_PROJECT = "AI_PENDING:PROJECT:";

    /** 截止提醒阈值：未来 3 天内。 */
    public static final int DEADLINE_DAYS = 3;
    /** 长期未更新阈值：连续 7 天。 */
    public static final int INACTIVE_DAYS = 7;
    /** 应用运行期间检查间隔（分钟）。 */
    public static final int CHECK_INTERVAL_MINUTES = 30;

    private final NotificationDao notificationDao;
    private final ProjectDao projectDao;
    private final TaskDao taskDao;
    private final DevelopmentLogDao logDao;
    private final AiSuggestionDao aiSuggestionDao;

    public NotificationService(DatabaseManager db) {
        super(db);
        this.notificationDao = new NotificationDao(db);
        this.projectDao = new ProjectDao(db);
        this.taskDao = new TaskDao(db);
        this.logDao = new DevelopmentLogDao(db);
        this.aiSuggestionDao = new AiSuggestionDao(db);
    }

    /**
     * 执行一次通知检查（应用启动 / 每 30 分钟 / 手动刷新）。
     * 检查失败只记录日志，不向上抛出，避免影响应用正常使用（FR-NOTICE-006）。
     */
    public CheckResult checkAndGenerate() {
        return checkAndGenerate(LocalDateTime.now());
    }

    /** 便于测试注入时间基准。 */
    public CheckResult checkAndGenerate(LocalDateTime now) {
        CheckResult result = new CheckResult();
        try {
            LocalDate today = now.toLocalDate();
            String todayIso = today.format(DATE);
            String plus3Iso = today.plusDays(DEADLINE_DAYS).format(DATE);
            String inactiveBefore = now.minusDays(INACTIVE_DAYS).format(TS);

            // 1) 项目临近截止
            Map<String, Notification> deadlineProjects = new LinkedHashMap<>();
            for (Project p : projectDao.findDeadlineSoon(todayIso, plus3Iso)) {
                deadlineProjects.put(PREFIX_DEADLINE_PROJECT + p.getId(), build(
                        NotificationType.DEADLINE, p.getId(), null,
                        "项目即将到期：" + p.getProjectName(),
                        "预计完成日期 " + p.getExpectedEndDate() + "（未来 " + DEADLINE_DAYS + " 天内）",
                        PREFIX_DEADLINE_PROJECT + p.getId()));
            }
            syncPrefix(PREFIX_DEADLINE_PROJECT, deadlineProjects, result);

            // 2) 任务临近截止
            Map<String, Notification> deadlineTasks = new LinkedHashMap<>();
            for (Task t : taskDao.findUpcomingDue(todayIso, plus3Iso)) {
                deadlineTasks.put(PREFIX_DEADLINE_TASK + t.getId(), build(
                        NotificationType.DEADLINE, t.getProjectId(), t.getId(),
                        "任务即将截止：" + t.getTitle(),
                        "截止日期 " + t.getDueDate() + "（未来 " + DEADLINE_DAYS + " 天内）",
                        PREFIX_DEADLINE_TASK + t.getId()));
            }
            syncPrefix(PREFIX_DEADLINE_TASK, deadlineTasks, result);

            // 3) 任务逾期
            Map<String, Notification> overdueTasks = new LinkedHashMap<>();
            for (Task t : taskDao.findOverdue(todayIso)) {
                overdueTasks.put(PREFIX_TASK_OVERDUE + t.getId(), build(
                        NotificationType.TASK_OVERDUE, t.getProjectId(), t.getId(),
                        "任务已逾期：" + t.getTitle(),
                        "截止日期 " + t.getDueDate() + " 已过，任务仍未完成",
                        PREFIX_TASK_OVERDUE + t.getId()));
            }
            syncPrefix(PREFIX_TASK_OVERDUE, overdueTasks, result);

            // 4) 长期未更新：仅进行中项目，最近有效开发活动距今 >= 7 天
            Map<String, Notification> inactiveProjects = new LinkedHashMap<>();
            for (Project p : projectDao.findByStatus(ProjectStatus.IN_PROGRESS)) {
                String lastActivity = lastActivity(p);
                if (lastActivity != null && lastActivity.compareTo(inactiveBefore) <= 0) {
                    inactiveProjects.put(PREFIX_INACTIVE_PROJECT + p.getId(), build(
                            NotificationType.INACTIVE, p.getId(), null,
                            "项目长期未更新：" + p.getProjectName(),
                            "已连续 " + INACTIVE_DAYS + " 天无新的有效开发活动",
                            PREFIX_INACTIVE_PROJECT + p.getId()));
                }
            }
            syncPrefix(PREFIX_INACTIVE_PROJECT, inactiveProjects, result);

            // 5) AI 建议待处理：按项目聚合（暂停/删除项目不提醒）
            Map<String, Notification> aiPending = new LinkedHashMap<>();
            for (long[] row : aiSuggestionDao.countPendingByProject()) {
                long projectId = row[0];
                long count = row[1];
                Project p = projectDao.findById(projectId);
                if (p == null || p.getStatus() == ProjectStatus.PAUSED) {
                    continue;
                }
                aiPending.put(PREFIX_AI_PENDING_PROJECT + projectId, build(
                        NotificationType.AI_PENDING, projectId, null,
                        "有 " + count + " 条待处理的 AI 建议",
                        "项目「" + p.getProjectName() + "」存在待处理 AI 建议，请前往查看",
                        PREFIX_AI_PENDING_PROJECT + projectId));
            }
            syncPrefix(PREFIX_AI_PENDING_PROJECT, aiPending, result);
        } catch (Exception e) {
            log.error("通知检查失败（不影响应用使用）", e);
            result.failed = true;
            result.errorMessage = e.getMessage();
        }
        return result;
    }

    /**
     * 按前缀同步通知集合：删除条件已解除的旧通知，插入新满足条件的通知。
     * 同一 key 在条件持续期间不重复创建（去重）。
     */
    private void syncPrefix(String prefix, Map<String, Notification> desired, CheckResult result) {
        Set<String> existing = new HashSet<>(notificationDao.findDedupKeysByPrefix(prefix));
        // 条件解除：删除已不满足的 key（允许条件再次满足时产生新通知）
        for (String key : existing) {
            if (!desired.containsKey(key)) {
                notificationDao.deleteByDedupKey(key);
                result.removed++;
            }
        }
        // 新满足条件：不存在则创建
        for (Map.Entry<String, Notification> e : desired.entrySet()) {
            if (!existing.contains(e.getKey())) {
                notificationDao.insert(e.getValue());
                result.created++;
            }
        }
    }

    /** 项目最近有效开发活动时间：项目更新时间、最新日志、最新任务完成时间中的最大值。 */
    private String lastActivity(Project p) {
        String last = p.getUpdatedAt();
        String latestLog = logDao.latestRecordedAt(p.getId());
        if (latestLog != null && (last == null || latestLog.compareTo(last) > 0)) {
            last = latestLog;
        }
        String latestTaskDone = taskDao.latestCompletedAt(p.getId());
        if (latestTaskDone != null && (last == null || latestTaskDone.compareTo(last) > 0)) {
            last = latestTaskDone;
        }
        return last;
    }

    private Notification build(NotificationType type, Long projectId, Long taskId,
                               String title, String content, String dedupKey) {
        Notification n = new Notification();
        n.setNotificationType(type);
        n.setProjectId(projectId);
        n.setTaskId(taskId);
        n.setTitle(title);
        n.setContent(content);
        n.setDedupKey(dedupKey);
        return n;
    }

    // ===== 查询与状态更新 =====

    public List<Notification> listAll() {
        return notificationDao.findAll();
    }

    public List<Notification> listUnread() {
        return notificationDao.findUnread();
    }

    public long countUnread() {
        return notificationDao.countUnread();
    }

    public boolean markRead(long id) {
        return notificationDao.markRead(id) > 0;
    }

    public int markAllRead() {
        return notificationDao.markAllRead();
    }

    public boolean delete(long id) {
        return notificationDao.delete(id) > 0;
    }

    /** 一次检查的结果统计。 */
    public static class CheckResult {
        public int created;
        public int removed;
        public boolean failed;
        public String errorMessage;
    }
}
