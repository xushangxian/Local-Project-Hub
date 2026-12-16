package com.localprojecthub.service;

import com.localprojecthub.ai.AICollaborationDraft;
import com.localprojecthub.dao.AICollaborationDao;
import com.localprojecthub.dao.ProjectDao;
import com.localprojecthub.database.DatabaseManager;
import com.localprojecthub.exception.AIException;
import com.localprojecthub.exception.AppException;
import com.localprojecthub.model.AICollaboration;
import com.localprojecthub.model.DevelopmentLog;
import com.localprojecthub.model.Project;
import com.localprojecthub.model.enums.LogType;
import com.localprojecthub.model.enums.SourceType;
import com.localprojecthub.model.enums.VerificationStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * AI 协作服务（阶段六，SRS FR-AI-001/002/003/004/005）。
 *
 * <p>手动粘贴 AI 对话 → 整理为结构化草稿（{@link #organize}）→ 用户预览/编辑 →
 * 用户确认后保存为正式协作记录或开发日志（{@link #saveAsDevelopmentLog}）。
 * 全程不经用户确认不写正式数据（FR-AI-003）。验证状态默认为 PENDING，只有用户验证
 * PASSED 才可据此推进任务（FR-AI-004）。</p>
 */
public class AICollaborationService extends BaseService {

    private static final Logger log = LoggerFactory.getLogger(AICollaborationService.class);

    private final AICollaborationDao collaborationDao;
    private final ProjectDao projectDao;
    private final DevelopmentLogService logService;

    public AICollaborationService(DatabaseManager db) {
        super(db);
        this.collaborationDao = new AICollaborationDao(db);
        this.projectDao = new ProjectDao(db);
        this.logService = new DevelopmentLogService(db);
    }

    /** 创建协作记录（用户已确认保存后调用）。 */
    public long create(AICollaboration c) {
        validate(c);
        requireProjectExists(c.getProjectId());
        if (c.getVerificationStatus() == null) {
            c.setVerificationStatus(VerificationStatus.PENDING);
        }
        long id = collaborationDao.insert(c);
        log.info("创建 AI 协作记录: id={}, projectId={}", id, c.getProjectId());
        return id;
    }

    public boolean update(AICollaboration c) {
        validate(c);
        return collaborationDao.update(c) > 0;
    }

    public AICollaboration getById(long id) {
        AICollaboration c = collaborationDao.findById(id);
        if (c == null) {
            throw new AppException("AI 协作记录不存在: id=" + id);
        }
        return c;
    }

    public List<AICollaboration> listByProject(long projectId) {
        return collaborationDao.findByProject(projectId);
    }

    /**
     * 把粘贴的 AI 对话整理为结构化草稿（FR-AI-002）。
     *
     * <p>第一版采用确定性拆分规则：按常见标签识别字段，未识别部分归入 AI 输出与摘要。
     * 结果仅作为候选草稿供预览，不写库。</p>
     */
    public AICollaborationDraft organize(String pastedContent) {
        if (pastedContent == null || pastedContent.isBlank()) {
            throw new AIException("粘贴内容为空，无法整理");
        }
        AICollaborationDraft draft = new AICollaborationDraft();
        draft.setOriginalContent(pastedContent);
        draft.setToolName(extract(pastedContent, "AI 工具", "工具", "模型"));
        draft.setTaskDescription(extract(pastedContent, "协作任务", "任务", "目标"));
        draft.setAiOutput(extract(pastedContent, "AI 完成内容", "完成内容", "AI 输出", "输出"));
        draft.setUserVerification(extract(pastedContent, "验证结果", "用户验证"));

        String summary = extract(pastedContent, "开发过程摘要", "过程摘要", "摘要");
        if (summary == null) {
            // 降级：取前 200 字作为摘要
            summary = pastedContent.length() > 200 ? pastedContent.substring(0, 200) + "…" : pastedContent;
        }
        draft.setDevelopmentSummary(summary);
        return draft;
    }

    /**
     * 用户确认后，把整理草稿保存为正式开发日志（SourceType.AI_ASSISTED，FR-AI-003）。
     *
     * @param userConfirmed 用户是否已明确确认保存。false 时拒绝——未经确认不写正式项目记录。
     */
    public long saveAsDevelopmentLog(long projectId, AICollaborationDraft draft, boolean userConfirmed) {
        if (!userConfirmed) {
            throw new AIException("未获用户确认，不能保存 AI 整理结果为正式开发日志");
        }
        requireProjectExists(projectId);
        if (draft == null) {
            throw new AppException("整理草稿为空");
        }
        DevelopmentLog l = new DevelopmentLog();
        l.setProjectId(projectId);
        String title = draft.getTaskDescription() == null || draft.getTaskDescription().isBlank()
                ? "AI 协作整理（" + (draft.getToolName() == null ? "未标注工具" : draft.getToolName()) + "）"
                : draft.getTaskDescription();
        l.setTitle(title);
        StringBuilder content = new StringBuilder();
        content.append("【AI 工具】").append(nvl(draft.getToolName())).append("\n")
                .append("【AI 完成内容】").append(nvl(draft.getAiOutput())).append("\n\n")
                .append("【开发过程摘要】").append(nvl(draft.getDevelopmentSummary())).append("\n\n")
                .append("【原始对话/需求】\n").append(nvl(draft.getOriginalContent()));
        l.setContent(content.toString());
        l.setLogType(LogType.OTHER);
        l.setSourceType(SourceType.AI_ASSISTED);
        return logService.create(l);
    }

    /**
     * 更新验证状态（FR-AI-004）。仅用户显式验证后调用；PASSED 表示用户已验证 AI 输出。
     */
    public boolean verify(long id, VerificationStatus status, String userVerification) {
        return collaborationDao.updateVerification(id, status, userVerification) > 0;
    }

    public boolean delete(long id) {
        return collaborationDao.delete(id) > 0;
    }

    /** 从文本中按若干标签提取字段值（取 "标签：内容" 或 "【标签】内容" 形式的第一行）。 */
    private String extract(String text, String... labels) {
        String[] lines = text.split("\\r?\\n");
        for (String label : labels) {
            for (String raw : lines) {
                String line = raw.trim();
                String v = extractAfter(line, "【" + label + "】");
                if (v == null) v = extractAfter(line, label + "：");
                if (v == null) v = extractAfter(line, label + ":");
                if (v != null && !v.isBlank()) return v.trim();
            }
        }
        return null;
    }

    private String extractAfter(String line, String prefix) {
        if (line.startsWith(prefix)) {
            return line.substring(prefix.length()).trim();
        }
        return null;
    }

    private void validate(AICollaboration c) {
        requireNonBlank(c.getTaskDescription(), "协作任务");
        if (c.getProjectId() <= 0) {
            throw new AppException("AI 协作记录必须属于一个项目");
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
