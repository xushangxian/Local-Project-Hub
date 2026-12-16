package com.localprojecthub.service;

import com.localprojecthub.dao.DevelopmentLogDao;
import com.localprojecthub.dao.ProjectDao;
import com.localprojecthub.dao.ProjectMaterialDao;
import com.localprojecthub.dao.ProjectSummaryDao;
import com.localprojecthub.dao.ProjectSummaryVersionDao;
import com.localprojecthub.dao.TaskDao;
import com.localprojecthub.database.DatabaseManager;
import com.localprojecthub.exception.AIException;
import com.localprojecthub.exception.AppException;
import com.localprojecthub.model.DevelopmentLog;
import com.localprojecthub.model.Project;
import com.localprojecthub.model.ProjectMaterial;
import com.localprojecthub.model.ProjectSummary;
import com.localprojecthub.model.Task;
import com.localprojecthub.model.enums.SummaryType;
import com.localprojecthub.model.enums.TaskStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * 项目总结服务（阶段六，SRS FR-SUM-001~004、FR-AI-010/011/015）。
 *
 * <p>基于本地数据聚合生成「候选总结」（阶段总结 / 最终总结 / 项目介绍草稿），
 * AI 生成的总结必须经用户预览 + 确认才保存为正式版本（FR-SUM-004）。正式保存/更新时
 * 在同一事务内写入历史版本 project_summary_versions（版本递增）。</p>
 */
public class ProjectSummaryService extends BaseService {

    private static final Logger log = LoggerFactory.getLogger(ProjectSummaryService.class);

    private final ProjectSummaryDao summaryDao;
    private final ProjectSummaryVersionDao versionDao;
    private final ProjectDao projectDao;
    private final TaskDao taskDao;
    private final DevelopmentLogDao logDao;
    private final ProjectMaterialDao materialDao;

    public ProjectSummaryService(DatabaseManager db) {
        super(db);
        this.summaryDao = new ProjectSummaryDao(db);
        this.versionDao = new ProjectSummaryVersionDao(db);
        this.projectDao = new ProjectDao(db);
        this.taskDao = new TaskDao(db);
        this.logDao = new DevelopmentLogDao(db);
        this.materialDao = new ProjectMaterialDao(db);
    }

    // ===== 候选生成（不写库，供预览/编辑） =====

    /** 生成阶段总结候选（FR-AI-010）：聚合开发日志 + 任务状态。 */
    public ProjectSummary draftStageSummary(long projectId) {
        Project p = requireProject(projectId);
        ProjectSummary s = baseSummary(p, SummaryType.STAGE);
        s.setContent(buildSummaryContent(p, SummaryType.STAGE));
        return s;
    }

    /** 生成最终总结候选（FR-AI-015）。 */
    public ProjectSummary draftFinalSummary(long projectId) {
        Project p = requireProject(projectId);
        ProjectSummary s = baseSummary(p, SummaryType.FINAL);
        s.setContent(buildSummaryContent(p, SummaryType.FINAL));
        return s;
    }

    /** 生成项目介绍候选（FR-AI-011）：基于项目描述、资料与技术栈。 */
    public ProjectSummary draftProjectIntro(long projectId) {
        Project p = requireProject(projectId);
        ProjectSummary s = baseSummary(p, SummaryType.STAGE);
        StringBuilder sb = new StringBuilder();
        sb.append("# ").append(p.getProjectName()).append("\n\n");
        sb.append(p.getDescription() == null || p.getDescription().isBlank()
                ? "（项目描述为空，请补充）" : p.getDescription()).append("\n\n");
        sb.append("## 核心资料\n");
        List<ProjectMaterial> materials = materialDao.findByProject(projectId);
        if (materials.isEmpty()) {
            sb.append("（暂无关联资料）\n");
        } else {
            for (ProjectMaterial m : materials) {
                sb.append("- ").append(m.getMaterialName()).append("（").append(m.getMaterialType()).append("）\n");
            }
        }
        s.setContent(sb.toString());
        return s;
    }

    // ===== 正式保存（用户确认后） =====

    /**
     * 用户确认后保存正式总结（含历史版本，事务）。
     *
     * @param userConfirmed 必须 true；false 时拒绝——AI 内容未经确认不得保存（FR-SUM-004）。
     */
    public long save(ProjectSummary s, boolean userConfirmed) {
        if (!userConfirmed) {
            throw new AIException("未获用户确认，不能保存 AI 生成的总结");
        }
        validate(s);
        requireProject(s.getProjectId());
        try {
            return db.inTransaction(conn -> {
                long id = summaryDao.insertOn(conn, s);
                versionDao.insertOn(conn, id, s.getProjectId(), 1, s.getContent(), s.isAiGenerated());
                return id;
            });
        } catch (AppException e) {
            throw e;
        } catch (Exception e) {
            throw new AppException("保存项目总结失败: " + e.getMessage(), e);
        }
    }

    /** 更新正式总结（用户已确认），并在事务内追加新版本。 */
    public boolean update(ProjectSummary s, boolean userConfirmed) {
        if (!userConfirmed) {
            throw new AIException("未获用户确认，不能更新 AI 生成的总结");
        }
        validate(s);
        try {
            return db.inTransaction(conn -> {
                int rows = summaryDao.update(s);
                if (rows > 0) {
                    int next = versionDao.maxVersionOn(conn, s.getId()) + 1;
                    versionDao.insertOn(conn, s.getId(), s.getProjectId(), next, s.getContent(), s.isAiGenerated());
                }
                return rows > 0;
            });
        } catch (AppException e) {
            throw e;
        } catch (Exception e) {
            throw new AppException("更新项目总结失败: " + e.getMessage(), e);
        }
    }

    public ProjectSummary getById(long id) {
        ProjectSummary s = summaryDao.findById(id);
        if (s == null) {
            throw new AppException("项目总结不存在: id=" + id);
        }
        return s;
    }

    public List<ProjectSummary> listByProject(long projectId) {
        return summaryDao.findByProject(projectId);
    }

    public boolean delete(long id) {
        return summaryDao.delete(id) > 0;
    }

    // ===== 内部聚合 =====

    private ProjectSummary baseSummary(Project p, SummaryType type) {
        ProjectSummary s = new ProjectSummary();
        s.setProjectId(p.getId());
        s.setSummaryType(type);
        s.setAiGenerated(true);
        s.setBackground(p.getDescription());
        return s;
    }

    private String buildSummaryContent(Project p, SummaryType type) {
        StringBuilder sb = new StringBuilder();
        sb.append("# ").append(type == SummaryType.FINAL ? "最终总结" : "阶段总结")
                .append("：").append(p.getProjectName()).append("\n\n");
        sb.append("## 项目背景\n")
                .append(nvl(p.getDescription())).append("\n\n");

        // 技术栈（若有）
        sb.append("## 技术栈\n");
        try {
            List<com.localprojecthub.model.TechStack> stacks =
                    new com.localprojecthub.dao.TechStackDao(db).findByProject(p.getId());
            if (stacks.isEmpty()) sb.append("（未登记）\n");
            else for (com.localprojecthub.model.TechStack t : stacks) sb.append("- ").append(t.getStackName()).append("\n");
        } catch (Exception e) {
            sb.append("（读取失败）\n");
        }
        sb.append("\n");

        // 任务完成情况
        List<Task> tasks = taskDao.findByProject(p.getId());
        int total = 0, done = 0;
        for (Task t : tasks) {
            if (t.isDeleted() || t.getStatus() == TaskStatus.CANCELLED) continue;
            total++;
            if (t.getStatus() == TaskStatus.COMPLETED) done++;
        }
        sb.append("## 完成情况\n有效任务 ").append(total).append(" 项，已完成 ").append(done)
                .append(" 项，完成率 ").append(total == 0 ? 0 : (done * 100 / total)).append("%\n\n");

        // 开发记录摘要
        sb.append("## 开发过程\n");
        List<DevelopmentLog> logs = logDao.findByProject(p.getId());
        if (logs.isEmpty()) {
            sb.append("（暂无开发日志）\n");
        } else {
            int n = Math.min(logs.size(), 10);
            for (int i = 0; i < n; i++) {
                sb.append("- ").append(nvl(logs.get(i).getTitle())).append("\n");
            }
        }
        sb.append("\n> 以上为基于本地数据生成的候选总结，请审阅编辑后再确认保存。\n");
        return sb.toString();
    }

    private void validate(ProjectSummary s) {
        if (s == null || s.getProjectId() <= 0) {
            throw new AppException("项目总结必须属于一个项目");
        }
        requireNonBlank(s.getContent(), "总结内容");
        if (s.getSummaryType() == null) {
            s.setSummaryType(SummaryType.STAGE);
        }
    }

    private Project requireProject(long projectId) {
        Project p = projectDao.findById(projectId);
        if (p == null) {
            throw new AppException("项目不存在或已被删除: id=" + projectId);
        }
        return p;
    }

    private String nvl(String s) { return s == null ? "" : s; }
}
