package com.localprojecthub.service;

import com.localprojecthub.dao.AICollaborationDao;
import com.localprojecthub.dao.DevelopmentLogDao;
import com.localprojecthub.dao.MilestoneDao;
import com.localprojecthub.dao.ProjectDao;
import com.localprojecthub.dao.ProjectSummaryDao;
import com.localprojecthub.dao.TechnicalDecisionDao;
import com.localprojecthub.dao.TaskDao;
import com.localprojecthub.database.DatabaseManager;
import com.localprojecthub.model.AICollaboration;
import com.localprojecthub.model.DevelopmentLog;
import com.localprojecthub.model.Milestone;
import com.localprojecthub.model.Project;
import com.localprojecthub.model.ProjectSummary;
import com.localprojecthub.model.Task;
import com.localprojecthub.model.TechnicalDecision;
import com.localprojecthub.model.TimelineEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 项目时间线服务（数据库设计文档 7.3、SRS FR-LOG-004）。
 *
 * <p>时间线不建独立表，查询时从各业务记录派生聚合：项目创建、项目状态变化、
 * 任务完成、里程碑完成、开发日志、技术决策、AI 协作、项目总结（阶段六已纳入）。
 * 事件按 eventTime 倒序排列。</p>
 */
public class TimelineService extends BaseService {

    private static final Logger log = LoggerFactory.getLogger(TimelineService.class);

    private final ProjectDao projectDao;
    private final TaskDao taskDao;
    private final MilestoneDao milestoneDao;
    private final DevelopmentLogDao logDao;
    private final TechnicalDecisionDao decisionDao;
    private final AICollaborationDao collaborationDao;
    private final ProjectSummaryDao summaryDao;

    public TimelineService(DatabaseManager db) {
        super(db);
        this.projectDao = new ProjectDao(db);
        this.taskDao = new TaskDao(db);
        this.milestoneDao = new MilestoneDao(db);
        this.logDao = new DevelopmentLogDao(db);
        this.decisionDao = new TechnicalDecisionDao(db);
        this.collaborationDao = new AICollaborationDao(db);
        this.summaryDao = new ProjectSummaryDao(db);
    }

    /** 聚合某项目的全部时间线事件，按时间倒序。 */
    public List<TimelineEvent> build(long projectId) {
        List<TimelineEvent> events = new ArrayList<>();

        // 1. 项目创建
        Project p = projectDao.findById(projectId);
        if (p != null) {
            events.add(new TimelineEvent(TimelineEvent.Source.PROJECT_CREATED,
                    p.getCreatedAt(), "项目创建：" + p.getProjectName(),
                    p.getDescription(), p.getId(), projectId));
        }

        // 2. 任务完成（completed_at 非空）
        for (Task t : taskDao.findByProject(projectId)) {
            if (t.getCompletedAt() != null && !t.getCompletedAt().isBlank()) {
                events.add(new TimelineEvent(TimelineEvent.Source.TASK_COMPLETED,
                        t.getCompletedAt(), "任务完成：" + t.getTitle(),
                        t.getDescription(), t.getId(), projectId));
            }
        }

        // 3. 里程碑完成（completed_at 非空）
        for (Milestone m : milestoneDao.findByProject(projectId)) {
            if (m.getCompletedAt() != null && !m.getCompletedAt().isBlank()) {
                events.add(new TimelineEvent(TimelineEvent.Source.MILESTONE_COMPLETED,
                        m.getCompletedAt(), "阶段完成：" + m.getMilestoneName(),
                        m.getDescription(), m.getId(), projectId));
            }
        }

        // 4. 开发日志
        for (DevelopmentLog l : logDao.findByProject(projectId)) {
            events.add(new TimelineEvent(TimelineEvent.Source.DEV_LOG,
                    l.getRecordedAt(), l.getTitle(), l.getContent(), l.getId(), projectId));
        }

        // 5. 技术决策
        for (TechnicalDecision d : decisionDao.findByProject(projectId)) {
            events.add(new TimelineEvent(TimelineEvent.Source.TECH_DECISION,
                    d.getCreatedAt(), "技术决策：" + d.getTitle(),
                    d.getFinalDecision(), d.getId(), projectId));
        }

        // 6. AI 协作（阶段六纳入）
        for (AICollaboration c : collaborationDao.findByProject(projectId)) {
            events.add(new TimelineEvent(TimelineEvent.Source.AI_COLLABORATION,
                    c.getCreatedAt(), "AI 协作：" + c.getTaskDescription(),
                    c.getAiOutput(), c.getId(), projectId));
        }

        // 7. 项目总结（阶段六纳入）
        for (ProjectSummary s : summaryDao.findByProject(projectId)) {
            events.add(new TimelineEvent(TimelineEvent.Source.PROJECT_SUMMARY,
                    s.getCreatedAt(), (s.getSummaryType() == com.localprojecthub.model.enums.SummaryType.FINAL
                    ? "最终总结：" : "阶段总结：") + "项目总结",
                    s.getContent(), s.getId(), projectId));
        }

        events.sort(Comparator.comparing(TimelineEvent::getEventTime,
                Comparator.nullsLast(Comparator.reverseOrder())));
        return events;
    }

    /**
     * 项目状态变化事件：第一版不建 project_events 表，
     * 从 projects.updated_at 与当前状态派生一条「状态变化」提示。
     * 供 UI 在需要时展示。
     */
    public TimelineEvent latestStatusEvent(long projectId) {
        Project p = projectDao.findById(projectId);
        if (p == null || p.getUpdatedAt() == null) {
            return null;
        }
        return new TimelineEvent(TimelineEvent.Source.PROJECT_STATUS,
                p.getUpdatedAt(), "状态更新：" + statusText(p.getStatus().name()),
                "项目当前状态", p.getId(), projectId);
    }

    private String statusText(String status) {
        return switch (status) {
            case "NOT_STARTED" -> "未开始";
            case "IN_PROGRESS" -> "进行中";
            case "COMPLETED" -> "已完成";
            case "PAUSED" -> "已暂停";
            default -> status;
        };
    }
}
