-- ============================================================
-- Local Project Hub 数据库建表脚本
-- 依据《数据库设计文档 V1.1》第 4/5/6/10 章
-- 结构版本：PRAGMA user_version = 1
-- 字段日期时间统一使用 ISO 8601 TEXT（含时分秒）：2026-12-16T14:30:00
-- ============================================================

-- ---------- 4.1 项目性质表 ----------
CREATE TABLE IF NOT EXISTS project_types (
    id          INTEGER PRIMARY KEY AUTOINCREMENT,
    type_name   TEXT    NOT NULL UNIQUE,
    description TEXT    NULL,
    created_at  TEXT    NOT NULL
);

-- ---------- 4.2 技术栈表 ----------
CREATE TABLE IF NOT EXISTS tech_stacks (
    id          INTEGER PRIMARY KEY AUTOINCREMENT,
    stack_name  TEXT    NOT NULL UNIQUE,
    category    TEXT    NULL,
    description TEXT    NULL,
    created_at  TEXT    NOT NULL
);

-- ---------- 4.3 项目主表 ----------
CREATE TABLE IF NOT EXISTS projects (
    id                 INTEGER PRIMARY KEY AUTOINCREMENT,
    project_name       TEXT    NOT NULL,
    description        TEXT    NULL,
    project_type_id    INTEGER NULL REFERENCES project_types(id),
    status             TEXT    NOT NULL DEFAULT 'NOT_STARTED',
    progress_mode      TEXT    NOT NULL DEFAULT 'AUTO',
    auto_progress      REAL    NOT NULL DEFAULT 0 CHECK (auto_progress  >= 0 AND auto_progress  <= 100),
    manual_progress    REAL    NOT NULL DEFAULT 0 CHECK (manual_progress >= 0 AND manual_progress <= 100),
    start_date         TEXT    NULL,
    expected_end_date  TEXT    NULL,
    actual_end_date    TEXT    NULL,
    main_directory_id  INTEGER NULL,
    sort_order         INTEGER NOT NULL DEFAULT 0,
    created_at         TEXT    NOT NULL,
    updated_at         TEXT    NOT NULL,
    is_deleted         INTEGER NOT NULL DEFAULT 0 CHECK (is_deleted IN (0, 1)),
    deleted_at         TEXT    NULL,
    CHECK (status IN ('NOT_STARTED', 'IN_PROGRESS', 'COMPLETED', 'PAUSED')),
    CHECK (progress_mode IN ('AUTO', 'MANUAL')),
    CHECK (is_deleted = 1 OR deleted_at IS NULL)
);

-- ---------- 4.4 项目技术栈关联表 ----------
CREATE TABLE IF NOT EXISTS project_tech_stacks (
    id            INTEGER PRIMARY KEY AUTOINCREMENT,
    project_id    INTEGER NOT NULL REFERENCES projects(id),
    tech_stack_id INTEGER NOT NULL REFERENCES tech_stacks(id),
    UNIQUE (project_id, tech_stack_id)
);

-- ---------- 4.5 项目目录表 ----------
CREATE TABLE IF NOT EXISTS project_directories (
    id                 INTEGER PRIMARY KEY AUTOINCREMENT,
    project_id         INTEGER NOT NULL REFERENCES projects(id),
    directory_name     TEXT    NOT NULL,
    directory_path     TEXT    NOT NULL,
    usage_type         TEXT    NOT NULL,
    is_main            INTEGER NOT NULL DEFAULT 0 CHECK (is_main IN (0, 1)),
    availability_status TEXT   NOT NULL DEFAULT 'UNKNOWN',
    created_at         TEXT    NOT NULL,
    updated_at         TEXT    NOT NULL,
    CHECK (usage_type IN ('SOURCE_CODE', 'DOCUMENT', 'SCREENSHOT', 'OTHER')),
    CHECK (availability_status IN ('AVAILABLE', 'MISSING', 'UNKNOWN'))
);

-- ---------- 4.6 项目任务表 ----------
CREATE TABLE IF NOT EXISTS tasks (
    id           INTEGER PRIMARY KEY AUTOINCREMENT,
    project_id   INTEGER NOT NULL REFERENCES projects(id),
    title        TEXT    NOT NULL,
    description  TEXT    NULL,
    status       TEXT    NOT NULL DEFAULT 'TODO',
    priority     TEXT    NOT NULL DEFAULT 'MEDIUM',
    due_date     TEXT    NULL,
    completed_at TEXT    NULL,
    sort_order   INTEGER NOT NULL DEFAULT 0,
    created_at   TEXT    NOT NULL,
    updated_at   TEXT    NOT NULL,
    is_deleted   INTEGER NOT NULL DEFAULT 0 CHECK (is_deleted IN (0, 1)),
    deleted_at   TEXT    NULL,
    CHECK (status IN ('TODO', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED')),
    CHECK (priority IN ('LOW', 'MEDIUM', 'HIGH', 'URGENT')),
    CHECK (is_deleted = 1 OR deleted_at IS NULL)
);

-- ---------- 4.7 阶段里程碑表 ----------
CREATE TABLE IF NOT EXISTS milestones (
    id             INTEGER PRIMARY KEY AUTOINCREMENT,
    project_id     INTEGER NOT NULL REFERENCES projects(id),
    milestone_name TEXT    NOT NULL,
    description     TEXT    NULL,
    planned_date   TEXT    NULL,
    completed_at   TEXT    NULL,
    status         TEXT    NOT NULL DEFAULT 'PENDING',
    sort_order     INTEGER NOT NULL DEFAULT 0,
    created_at     TEXT    NOT NULL,
    updated_at     TEXT    NOT NULL,
    CHECK (status IN ('PENDING', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED'))
);

-- ---------- 4.8 开发日志表 ----------
CREATE TABLE IF NOT EXISTS development_logs (
    id           INTEGER PRIMARY KEY AUTOINCREMENT,
    project_id   INTEGER NOT NULL REFERENCES projects(id),
    title        TEXT    NOT NULL,
    content      TEXT    NOT NULL,
    log_type     TEXT    NOT NULL,
    source_type  TEXT    NOT NULL,
    recorded_at  TEXT    NOT NULL,
    is_deleted   INTEGER NOT NULL DEFAULT 0 CHECK (is_deleted IN (0, 1)),
    deleted_at   TEXT    NULL,
    created_at   TEXT    NOT NULL,
    updated_at   TEXT    NOT NULL,
    CHECK (log_type IN ('DAILY', 'PROBLEM', 'SOLUTION', 'PROGRESS', 'OTHER')),
    CHECK (source_type IN ('MANUAL', 'AI_ASSISTED')),
    CHECK (is_deleted = 1 OR deleted_at IS NULL)
);

-- ---------- 4.9 日志任务关联表 ----------
CREATE TABLE IF NOT EXISTS log_tasks (
    id      INTEGER PRIMARY KEY AUTOINCREMENT,
    log_id  INTEGER NOT NULL REFERENCES development_logs(id),
    task_id INTEGER NOT NULL REFERENCES tasks(id),
    UNIQUE (log_id, task_id)
);

-- ---------- 4.10 AI 协作记录表 ----------
CREATE TABLE IF NOT EXISTS ai_collaborations (
    id                 INTEGER PRIMARY KEY AUTOINCREMENT,
    project_id         INTEGER NOT NULL REFERENCES projects(id),
    task_id            INTEGER NULL REFERENCES tasks(id),
    tool_name          TEXT    NULL,
    task_description   TEXT    NOT NULL,
    original_content   TEXT    NULL,
    ai_output          TEXT    NULL,
    user_verification  TEXT    NULL,
    verification_status TEXT   NOT NULL,
    created_at         TEXT    NOT NULL,
    updated_at         TEXT    NOT NULL,
    CHECK (verification_status IN ('PENDING', 'PASSED', 'FAILED'))
);

-- ---------- 4.11 AI 分析建议表 ----------
CREATE TABLE IF NOT EXISTS ai_suggestions (
    id              INTEGER PRIMARY KEY AUTOINCREMENT,
    project_id      INTEGER NOT NULL REFERENCES projects(id),
    suggestion_type TEXT    NOT NULL,
    title           TEXT    NOT NULL,
    content         TEXT    NOT NULL,
    related_task_id INTEGER NULL REFERENCES tasks(id),
    status          TEXT    NOT NULL DEFAULT 'PENDING',
    created_at      TEXT    NOT NULL,
    processed_at    TEXT    NULL,
    CHECK (suggestion_type IN ('NEXT_TASK', 'PROGRESS_ANALYSIS', 'RISK', 'TECHNICAL', 'SUMMARY', 'OTHER')),
    CHECK (status IN ('PENDING', 'ACCEPTED', 'IGNORED'))
);

-- ---------- 4.12 技术决策表 ----------
CREATE TABLE IF NOT EXISTS technical_decisions (
    id                 INTEGER PRIMARY KEY AUTOINCREMENT,
    project_id         INTEGER NOT NULL REFERENCES projects(id),
    title              TEXT    NOT NULL,
    background         TEXT    NULL,
    problem_description TEXT   NULL,
    candidate_solutions TEXT   NULL,
    advantages         TEXT    NULL,
    disadvantages      TEXT    NULL,
    final_decision     TEXT    NOT NULL,
    decision_reason    TEXT    NULL,
    related_ai_id      INTEGER NULL REFERENCES ai_collaborations(id),
    created_at         TEXT    NOT NULL,
    updated_at         TEXT    NOT NULL
);

-- ---------- 4.13 项目资料表 ----------
CREATE TABLE IF NOT EXISTS project_materials (
    id                 INTEGER PRIMARY KEY AUTOINCREMENT,
    project_id         INTEGER NOT NULL REFERENCES projects(id),
    material_name      TEXT    NOT NULL,
    material_path      TEXT    NOT NULL,
    material_type      TEXT    NOT NULL,
    description        TEXT    NULL,
    availability_status TEXT   NOT NULL DEFAULT 'UNKNOWN',
    created_at         TEXT    NOT NULL,
    updated_at         TEXT    NOT NULL,
    CHECK (material_type IN ('DOCUMENT', 'IMAGE', 'CODE', 'ARCHIVE', 'OTHER')),
    CHECK (availability_status IN ('AVAILABLE', 'MISSING', 'UNKNOWN'))
);

-- ---------- 4.14 项目总结表 ----------
CREATE TABLE IF NOT EXISTS project_summaries (
    id                 INTEGER PRIMARY KEY AUTOINCREMENT,
    project_id         INTEGER NOT NULL REFERENCES projects(id),
    summary_type       TEXT    NOT NULL,
    background         TEXT    NULL,
    technology_stack   TEXT    NULL,
    core_features      TEXT    NULL,
    development_process TEXT   NULL,
    problems_solutions TEXT    NULL,
    final_result       TEXT    NULL,
    personal_reflection TEXT   NULL,
    content            TEXT    NULL,
    is_ai_generated    INTEGER NOT NULL DEFAULT 0 CHECK (is_ai_generated IN (0, 1)),
    created_at         TEXT    NOT NULL,
    updated_at         TEXT    NOT NULL,
    CHECK (summary_type IN ('STAGE', 'FINAL'))
);

-- ---------- 4.15 通知表 ----------
CREATE TABLE IF NOT EXISTS notifications (
    id                INTEGER PRIMARY KEY AUTOINCREMENT,
    project_id        INTEGER NULL REFERENCES projects(id),
    task_id           INTEGER NULL REFERENCES tasks(id),
    notification_type TEXT    NOT NULL,
    title             TEXT    NOT NULL,
    content           TEXT    NULL,
    is_read           INTEGER NOT NULL DEFAULT 0 CHECK (is_read IN (0, 1)),
    dedup_key         TEXT    NULL,
    created_at        TEXT    NOT NULL,
    read_at           TEXT    NULL,
    CHECK (notification_type IN ('DEADLINE', 'INACTIVE', 'AI_PENDING', 'TASK_OVERDUE'))
);

-- ---------- 4.16 应用设置表 ----------
CREATE TABLE IF NOT EXISTS app_settings (
    id            INTEGER PRIMARY KEY AUTOINCREMENT,
    setting_key   TEXT NOT NULL UNIQUE,
    setting_value TEXT NULL,
    updated_at    TEXT NOT NULL
);

-- ---------- 4.17 备份记录表 ----------
CREATE TABLE IF NOT EXISTS backup_records (
    id          INTEGER PRIMARY KEY AUTOINCREMENT,
    backup_path TEXT    NOT NULL,
    backup_type TEXT    NOT NULL,
    file_size   INTEGER NULL,
    status      TEXT    NOT NULL,
    description TEXT    NULL,
    created_at  TEXT    NOT NULL,
    CHECK (backup_type IN ('AUTO', 'MANUAL')),
    CHECK (status IN ('SUCCESS', 'FAILED'))
);

-- ---------- 4.18 任务里程碑关联表 ----------
CREATE TABLE IF NOT EXISTS task_milestone_relations (
    id           INTEGER PRIMARY KEY AUTOINCREMENT,
    milestone_id INTEGER NOT NULL REFERENCES milestones(id),
    task_id      INTEGER NOT NULL REFERENCES tasks(id),
    created_at   TEXT    NOT NULL,
    UNIQUE (milestone_id, task_id)
);

-- ---------- 4.19 开发日志历史版本表 ----------
CREATE TABLE IF NOT EXISTS development_log_versions (
    id          INTEGER PRIMARY KEY AUTOINCREMENT,
    log_id      INTEGER NOT NULL REFERENCES development_logs(id),
    title       TEXT    NOT NULL,
    content     TEXT    NOT NULL,
    log_type    TEXT    NULL,
    source_type TEXT    NULL,
    recorded_at TEXT    NULL,
    version_no  INTEGER NOT NULL,
    created_at  TEXT    NOT NULL,
    UNIQUE (log_id, version_no)
);

-- ---------- 4.20 项目总结历史版本表 ----------
CREATE TABLE IF NOT EXISTS project_summary_versions (
    id               INTEGER PRIMARY KEY AUTOINCREMENT,
    summary_id       INTEGER NOT NULL REFERENCES project_summaries(id),
    project_id       INTEGER NOT NULL REFERENCES projects(id),
    version_no       INTEGER NOT NULL,
    content          TEXT    NULL,
    is_ai_generated  INTEGER NOT NULL DEFAULT 0 CHECK (is_ai_generated IN (0, 1)),
    created_at       TEXT    NOT NULL,
    UNIQUE (summary_id, version_no)
);

-- ============================================================
-- 第 6 章：索引设计（16 个）
-- ============================================================
CREATE INDEX IF NOT EXISTS idx_projects_status        ON projects(status);
CREATE INDEX IF NOT EXISTS idx_projects_deleted       ON projects(is_deleted);
CREATE INDEX IF NOT EXISTS idx_projects_updated       ON projects(updated_at);
CREATE INDEX IF NOT EXISTS idx_tasks_project          ON tasks(project_id);
CREATE INDEX IF NOT EXISTS idx_tasks_status           ON tasks(project_id, status);
CREATE INDEX IF NOT EXISTS idx_tasks_due              ON tasks(due_date);
CREATE INDEX IF NOT EXISTS idx_logs_project_time      ON development_logs(project_id, recorded_at);
CREATE INDEX IF NOT EXISTS idx_materials_project      ON project_materials(project_id);
CREATE INDEX IF NOT EXISTS idx_ai_suggestions_status  ON ai_suggestions(project_id, status);
CREATE INDEX IF NOT EXISTS idx_notifications_read     ON notifications(is_read, created_at);
CREATE INDEX IF NOT EXISTS idx_directories_project    ON project_directories(project_id);
CREATE INDEX IF NOT EXISTS idx_task_milestone_task    ON task_milestone_relations(task_id);
CREATE INDEX IF NOT EXISTS idx_task_milestone_milestone ON task_milestone_relations(milestone_id);
CREATE INDEX IF NOT EXISTS idx_log_versions_log       ON development_log_versions(log_id);
CREATE INDEX IF NOT EXISTS idx_summary_versions_summary ON project_summary_versions(summary_id);
CREATE INDEX IF NOT EXISTS idx_notifications_dedup    ON notifications(dedup_key);

-- ============================================================
-- 第 7.1 节：任务变化时自动重算项目进度（等权、排除已删除与已取消）
-- 通过触发器保证无论从 DAO 还是原生 SQL 写入，进度都保持一致
-- ============================================================
CREATE TRIGGER IF NOT EXISTS trg_tasks_progress_after_insert
AFTER INSERT ON tasks
BEGIN
    UPDATE projects SET auto_progress = (
        SELECT CASE WHEN COUNT(*) = 0 THEN 0
                    ELSE 100.0 * SUM(CASE WHEN status = 'COMPLETED' THEN 1 ELSE 0 END) / COUNT(*)
               END
        FROM tasks WHERE project_id = NEW.project_id AND is_deleted = 0 AND status <> 'CANCELLED'
    ) WHERE id = NEW.project_id;
END;

CREATE TRIGGER IF NOT EXISTS trg_tasks_progress_after_update
AFTER UPDATE OF status, is_deleted, project_id ON tasks
BEGIN
    UPDATE projects SET auto_progress = (
        SELECT CASE WHEN COUNT(*) = 0 THEN 0
                    ELSE 100.0 * SUM(CASE WHEN status = 'COMPLETED' THEN 1 ELSE 0 END) / COUNT(*)
               END
        FROM tasks WHERE project_id = NEW.project_id AND is_deleted = 0 AND status <> 'CANCELLED'
    ) WHERE id = NEW.project_id;
    -- 任务迁移到新项目时，旧项目也需重算
    UPDATE projects SET auto_progress = (
        SELECT CASE WHEN COUNT(*) = 0 THEN 0
                    ELSE 100.0 * SUM(CASE WHEN status = 'COMPLETED' THEN 1 ELSE 0 END) / COUNT(*)
               END
        FROM tasks WHERE project_id = OLD.project_id AND is_deleted = 0 AND status <> 'CANCELLED'
    ) WHERE id = OLD.project_id AND OLD.project_id <> NEW.project_id;
END;

CREATE TRIGGER IF NOT EXISTS trg_tasks_progress_after_delete
AFTER DELETE ON tasks
BEGIN
    UPDATE projects SET auto_progress = (
        SELECT CASE WHEN COUNT(*) = 0 THEN 0
                    ELSE 100.0 * SUM(CASE WHEN status = 'COMPLETED' THEN 1 ELSE 0 END) / COUNT(*)
               END
        FROM tasks WHERE project_id = OLD.project_id AND is_deleted = 0 AND status <> 'CANCELLED'
    ) WHERE id = OLD.project_id;
END;

-- ============================================================
-- 第 10.1 节：初始化默认数据（仅当表为空时插入，避免重复初始化覆盖用户数据）
-- ============================================================
INSERT OR IGNORE INTO project_types (type_name, description, created_at) VALUES
    ('课程设计', '课程相关的设计类项目', strftime('%Y-%m-%dT%H:%M:%S','now')),
    ('个人项目', '个人兴趣或自用项目', strftime('%Y-%m-%dT%H:%M:%S','now')),
    ('毕业设计', '毕业设计项目', strftime('%Y-%m-%dT%H:%M:%S','now')),
    ('练习项目', '用于练习技术的项目', strftime('%Y-%m-%dT%H:%M:%S','now')),
    ('其他',     '其他类型的项目',     strftime('%Y-%m-%dT%H:%M:%S','now'));

INSERT OR IGNORE INTO tech_stacks (stack_name, category, description, created_at) VALUES
    ('Java',           '语言',   NULL, strftime('%Y-%m-%dT%H:%M:%S','now')),
    ('C',              '语言',   NULL, strftime('%Y-%m-%dT%H:%M:%S','now')),
    ('C++',            '语言',   NULL, strftime('%Y-%m-%dT%H:%M:%S','now')),
    ('Python',         '语言',   NULL, strftime('%Y-%m-%dT%H:%M:%S','now')),
    ('Kotlin',         '语言',   NULL, strftime('%Y-%m-%dT%H:%M:%S','now')),
    ('Android',        '平台',   NULL, strftime('%Y-%m-%dT%H:%M:%S','now')),
    ('JavaScript',     '语言',   NULL, strftime('%Y-%m-%dT%H:%M:%S','now')),
    ('HTML',           '前端',   NULL, strftime('%Y-%m-%dT%H:%M:%S','now')),
    ('CSS',            '前端',   NULL, strftime('%Y-%m-%dT%H:%M:%S','now')),
    ('Vue',            '前端框架', NULL, strftime('%Y-%m-%dT%H:%M:%S','now')),
    ('React',          '前端框架', NULL, strftime('%Y-%m-%dT%H:%M:%S','now')),
    ('SQLite',         '数据库', NULL, strftime('%Y-%m-%dT%H:%M:%S','now')),
    ('MySQL',          '数据库', NULL, strftime('%Y-%m-%dT%H:%M:%S','now')),
    ('嵌入式开发',      '领域',   NULL, strftime('%Y-%m-%dT%H:%M:%S','now'));

INSERT OR IGNORE INTO app_settings (setting_key, setting_value, updated_at) VALUES
    ('default_project_view', 'LIST',      strftime('%Y-%m-%dT%H:%M:%S','now')),
    ('auto_backup_enabled',  'true',      strftime('%Y-%m-%dT%H:%M:%S','now')),
    ('auto_backup_interval', '1',         strftime('%Y-%m-%dT%H:%M:%S','now')),
    ('notification_enabled', 'true',      strftime('%Y-%m-%dT%H:%M:%S','now'));
