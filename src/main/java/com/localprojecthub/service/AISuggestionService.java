package com.localprojecthub.service;

import com.localprojecthub.dao.AiSuggestionDao;
import com.localprojecthub.dao.ProjectDao;
import com.localprojecthub.dao.TaskDao;
import com.localprojecthub.database.DatabaseManager;
import com.localprojecthub.exception.AIException;
import com.localprojecthub.exception.AppException;
import com.localprojecthub.model.AISuggestion;
import com.localprojecthub.model.Project;
import com.localprojecthub.model.Task;
import com.localprojecthub.model.enums.SuggestionStatus;
import com.localprojecthub.model.enums.SuggestionType;
import com.localprojecthub.model.enums.TaskStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * AI 建议服务（阶段六，SRS FR-AI-006/013/016、验收 5/6/7）。
 *
 * <p>核心边界：AI 的一切产出都是「候选建议」，以 PENDING 落入 ai_suggestions。
 * 三态流转为 PENDING → ACCEPTED/IGNORED。即使 ACCEPTED，要把建议转为正式任务
 * 仍必须调用 {@link #acceptAsTask(long, boolean, String)} 并显式传入 userConfirmed=true
 * 且由用户再次核对内容——AI 绝不未经确认修改正式任务或进度（FR-AI-004/016）。</p>
 */
public class AISuggestionService extends BaseService {

    private static final Logger log = LoggerFactory.getLogger(AISuggestionService.class);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ISO_LOCAL_DATE;

    private final AiSuggestionDao suggestionDao;
    private final ProjectDao projectDao;
    private final TaskDao taskDao;

    public AISuggestionService(DatabaseManager db) {
        super(db);
        this.suggestionDao = new AiSuggestionDao(db);
        this.projectDao = new ProjectDao(db);
        this.taskDao = new TaskDao(db);
    }

    public long create(AISuggestion s) {
        validate(s);
        requireProjectExists(s.getProjectId());
        long id = suggestionDao.insert(s);
        log.info("生成 AI 建议: id={}, projectId={}, type={}", id, s.getProjectId(), s.getSuggestionType());
        return id;
    }

    public boolean update(AISuggestion s) {
        validate(s);
        return suggestionDao.update(s) > 0;
    }

    public AISuggestion getById(long id) {
        AISuggestion s = suggestionDao.findById(id);
        if (s == null) {
            throw new AppException("AI 建议不存在: id=" + id);
        }
        return s;
    }

    public List<AISuggestion> listByProject(long projectId) {
        return suggestionDao.findByProject(projectId);
    }

    public List<AISuggestion> listByStatus(SuggestionStatus status) {
        return suggestionDao.findByStatus(status);
    }

    /** 忽略建议（三态之一）。 */
    public boolean ignore(long id) {
        return suggestionDao.updateStatus(id, SuggestionStatus.IGNORED) > 0;
    }

    /** 接受建议但不转成正式任务（仅状态流转为 ACCEPTED）。 */
    public boolean accept(long id) {
        return suggestionDao.updateStatus(id, SuggestionStatus.ACCEPTED) > 0;
    }

    /**
     * 将建议接受并转为正式任务——必须用户显式确认。
     *
     * @param id            建议 id
     * @param userConfirmed 用户是否已明确确认「创建正式任务」。false 时拒绝，AI 绝不自动建任务。
     * @param confirmedTitle 用户核对后的任务标题；为空则用建议标题
     * @return 新建任务 id
     */
    public long acceptAsTask(long id, boolean userConfirmed, String confirmedTitle) {
        if (!userConfirmed) {
            throw new AIException("未获用户确认，不能将 AI 建议写为正式任务");
        }
        AISuggestion s = getById(id);
        String title = confirmedTitle == null || confirmedTitle.isBlank() ? s.getTitle() : confirmedTitle.trim();
        requireNonBlank(title, "任务标题");

        final long taskId;
        try {
            taskId = db.inTransaction(conn -> {
                Task t = new Task();
                t.setProjectId(s.getProjectId());
                t.setTitle(title);
                t.setDescription("由 AI 建议转为正式任务（建议 #" + s.getId() + "）：\n" + nvl(s.getContent()));
                t.setStatus(TaskStatus.TODO);
                return taskDao.insertOn(conn, t);
            });
        } catch (AppException e) {
            throw e;
        } catch (Exception e) {
            throw new AppException("将建议转为任务失败: " + e.getMessage(), e);
        }
        suggestionDao.linkTask(id, taskId);
        log.info("AI 建议 #{} 经用户确认转为正式任务 #{}", id, taskId);
        return taskId;
    }

    public boolean delete(long id) {
        return suggestionDao.delete(id) > 0;
    }

    /**
     * 基于本地数据生成「下一步任务」建议候选（FR-AI-013，无 API Key 可用）。
     *
     * <p>规则：找出没有任何任务的项目，或有效任务数 < 3 的进行中项目，生成一条待办建议。
     * 仅生成候选（PENDING），不创建正式任务。</p>
     */
    public int generateNextTaskSuggestions() {
        int created = 0;
        List<Project> projects = projectDao.findAll();
        for (Project p : projects) {
            if (p.isDeleted()) continue;
            List<Task> tasks = taskDao.findByProject(p.getId());
            long active = tasks.stream()
                    .filter(t -> !t.isDeleted() && t.getStatus() != TaskStatus.CANCELLED)
                    .count();
            if (active < 3) {
                AISuggestion s = new AISuggestion();
                s.setProjectId(p.getId());
                s.setSuggestionType(SuggestionType.NEXT_TASK);
                s.setTitle("建议补充「" + p.getProjectName() + "」的后续任务");
                s.setContent("当前项目有效任务较少（" + active + " 项），建议拆解下一步可执行的开发任务。"
                        + "此为 AI 候选建议，需你确认后才会成为正式任务。");
                s.setStatus(SuggestionStatus.PENDING);
                suggestionDao.insert(s);
                created++;
            }
        }
        log.info("本地规则生成下一步任务建议 {} 条", created);
        return created;
    }

    /**
     * 生成「进度分析」建议候选（FR-AI-012，无 API Key 可用）。
     */
    public AISuggestion generateProgressAnalysis(long projectId) {
        Project p = projectDao.findById(projectId);
        if (p == null || p.isDeleted()) {
            throw new AppException("项目不存在或已被删除: id=" + projectId);
        }
        List<Task> tasks = taskDao.findByProject(projectId);
        int total = 0, done = 0, overdue = 0;
        String today = LocalDate.now().format(DATE);
        for (Task t : tasks) {
            if (t.isDeleted() || t.getStatus() == TaskStatus.CANCELLED) continue;
            total++;
            if (t.getStatus() == TaskStatus.COMPLETED) done++;
            if (t.getDueDate() != null && !t.getDueDate().isBlank()
                    && t.getDueDate().compareTo(today) < 0 && t.getStatus() != TaskStatus.COMPLETED) {
                overdue++;
            }
        }
        AISuggestion s = new AISuggestion();
        s.setProjectId(projectId);
        s.setSuggestionType(SuggestionType.PROGRESS_ANALYSIS);
        s.setTitle("进度分析：" + p.getProjectName());
        s.setContent("有效任务 " + total + " 项，已完成 " + done + " 项，逾期 " + overdue + " 项。"
                + (overdue > 0 ? "建议优先处理逾期任务。" : "当前无明显逾期风险。")
                + " 此为候选分析，供你参考。");
        s.setStatus(SuggestionStatus.PENDING);
        suggestionDao.insert(s);
        return s;
    }

    private void validate(AISuggestion s) {
        requireNonBlank(s.getTitle(), "建议标题");
        requireNonBlank(s.getContent(), "建议内容");
        if (s.getProjectId() <= 0) {
            throw new AppException("AI 建议必须属于一个项目");
        }
        if (s.getSuggestionType() == null) {
            s.setSuggestionType(SuggestionType.OTHER);
        }
        if (s.getStatus() == null) {
            s.setStatus(SuggestionStatus.PENDING);
        }
    }

    private void requireProjectExists(long projectId) {
        Project p = projectDao.findById(projectId);
        if (p == null) {
            throw new AppException("项目不存在或已被删除: id=" + projectId);
        }
    }

    private String nvl(String s) { return s == null ? "" : s; }
}
