package com.localprojecthub.service;

import com.localprojecthub.dao.ProjectDao;
import com.localprojecthub.dao.TechnicalDecisionDao;
import com.localprojecthub.database.DatabaseManager;
import com.localprojecthub.exception.AppException;
import com.localprojecthub.model.Project;
import com.localprojecthub.model.TechnicalDecision;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * 技术决策服务（数据库设计文档 4.12、SRS FR-DEC-001~003）。
 *
 * <p>保存选型背景、候选方案、优缺点对比与最终结论/理由；重要决策通过
 * {@link TimelineService} 自动进入项目时间线。</p>
 */
public class TechnicalDecisionService extends BaseService {

    private static final Logger log = LoggerFactory.getLogger(TechnicalDecisionService.class);

    private final TechnicalDecisionDao decisionDao;
    private final ProjectDao projectDao;

    public TechnicalDecisionService(DatabaseManager db) {
        super(db);
        this.decisionDao = new TechnicalDecisionDao(db);
        this.projectDao = new ProjectDao(db);
    }

    public long create(TechnicalDecision d) {
        validate(d);
        requireProjectExists(d.getProjectId());
        long id = decisionDao.insert(d);
        log.info("创建技术决策: id={}, projectId={}, title={}", id, d.getProjectId(), d.getTitle());
        return id;
    }

    public boolean update(TechnicalDecision d) {
        validate(d);
        return decisionDao.update(d) > 0;
    }

    public TechnicalDecision getById(long id) {
        TechnicalDecision d = decisionDao.findById(id);
        if (d == null) {
            throw new AppException("技术决策不存在: id=" + id);
        }
        return d;
    }

    public List<TechnicalDecision> listByProject(long projectId) {
        return decisionDao.findByProject(projectId);
    }

    public boolean delete(long id) {
        return decisionDao.delete(id) > 0;
    }

    private void validate(TechnicalDecision d) {
        requireNonBlank(d.getTitle(), "决策标题");
        requireNonBlank(d.getFinalDecision(), "最终结论");
        if (d.getProjectId() <= 0) {
            throw new AppException("技术决策必须属于一个项目");
        }
    }

    private void requireProjectExists(long projectId) {
        Project p = projectDao.findById(projectId);
        if (p == null) {
            throw new AppException("项目不存在或已被删除: id=" + projectId);
        }
    }
}
