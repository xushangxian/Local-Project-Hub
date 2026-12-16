package com.localprojecthub;

import com.localprojecthub.ai.AIFileRef;
import com.localprojecthub.ai.AIProviderConfig;
import com.localprojecthub.ai.AIRequestPreview;
import com.localprojecthub.ai.ApiKeyStore;
import com.localprojecthub.ai.InMemoryApiKeyStore;
import com.localprojecthub.ai.ManualPasteProvider;
import com.localprojecthub.dao.AICollaborationDao;
import com.localprojecthub.dao.AppSettingDao;
import com.localprojecthub.dao.AiSuggestionDao;
import com.localprojecthub.dao.ProjectSummaryDao;
import com.localprojecthub.dao.ProjectSummaryVersionDao;
import com.localprojecthub.exception.AIException;
import com.localprojecthub.model.AICollaboration;
import com.localprojecthub.model.AISuggestion;
import com.localprojecthub.model.DevelopmentLog;
import com.localprojecthub.model.Project;
import com.localprojecthub.model.ProjectSummary;
import com.localprojecthub.model.Task;
import com.localprojecthub.model.TimelineEvent;
import com.localprojecthub.model.enums.AIProviderType;
import com.localprojecthub.model.enums.Priority;
import com.localprojecthub.model.enums.ProgressMode;
import com.localprojecthub.model.enums.ProjectStatus;
import com.localprojecthub.model.enums.SourceType;
import com.localprojecthub.model.enums.SuggestionStatus;
import com.localprojecthub.model.enums.SuggestionType;
import com.localprojecthub.model.enums.SummaryType;
import com.localprojecthub.model.enums.TaskStatus;
import com.localprojecthub.model.enums.VerificationStatus;
import com.localprojecthub.service.AIAssistantService;
import com.localprojecthub.service.AICollaborationService;
import com.localprojecthub.service.AISuggestionService;
import com.localprojecthub.service.ProjectService;
import com.localprojecthub.service.ProjectSummaryService;
import com.localprojecthub.service.TimelineService;
import com.localprojecthub.service.TaskService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 阶段六业务测试：AI 助手与智能分析（开发实施计划阶段 6 的 7 条验收标准）。
 *
 * <p>重点验证 AI 边界：无 API Key 时基础功能正常、手动粘贴独立工作、AI 内容必须确认才保存、
 * AI 不能未经确认修改正式任务/进度、建议三态与关联、时间线纳入 AI 事件。</p>
 */
class AIAssistantPhase6Test extends DatabaseTestBase {

    private ProjectService projectService;
    private TaskService taskService;
    private AISuggestionService suggestionService;
    private AICollaborationService collaborationService;
    private ProjectSummaryService summaryService;
    private AIAssistantService assistantService;
    private TimelineService timelineService;
    private AiSuggestionDao suggestionDao;
    private AICollaborationDao collaborationDao;
    private ProjectSummaryDao summaryDao;
    private ProjectSummaryVersionDao versionDao;
    private ApiKeyStore keyStore;

    @BeforeEach
    void setUpServices() {
        projectService = new ProjectService(db);
        taskService = new TaskService(db);
        suggestionService = new AISuggestionService(db);
        collaborationService = new AICollaborationService(db);
        summaryService = new ProjectSummaryService(db);
        timelineService = new TimelineService(db);
        suggestionDao = new AiSuggestionDao(db);
        collaborationDao = new AICollaborationDao(db);
        summaryDao = new ProjectSummaryDao(db);
        versionDao = new ProjectSummaryVersionDao(db);
        keyStore = new InMemoryApiKeyStoreForTest();
        assistantService = new AIAssistantService(db, new AppSettingDao(db), keyStore);
    }

    /** 测试用内存 API Key 存储（仿真 Windows Credential Manager，不入库）。 */
    static class InMemoryApiKeyStoreForTest implements ApiKeyStore {
        private final java.util.Map<String, String> map = new java.util.HashMap<>();
        public void save(String p, String k) { map.put(p, k); }
        public String load(String p) { return map.get(p); }
        public void delete(String p) { map.remove(p); }
        public boolean exists(String p) { return map.containsKey(p); }
    }

    private long project(String name) {
        Project p = new Project();
        p.setProjectName(name);
        p.setDescription("测试项目描述");
        p.setStatus(ProjectStatus.IN_PROGRESS);
        p.setProgressMode(ProgressMode.AUTO);
        return projectService.create(p);
    }

    private long task(long projectId, String title) {
        Task t = new Task();
        t.setProjectId(projectId);
        t.setTitle(title);
        t.setStatus(TaskStatus.TODO);
        t.setPriority(Priority.MEDIUM);
        return taskService.create(t);
    }

    // ===== 验收 1：无 API Key 时基础项目管理功能正常 =====
    @Test
    void basicFunctionsWorkWithoutApiKey() throws Exception {
        long pid = project("无Key项目");
        assertFalse(assistantService.hasApiKey(assistantService.loadConfig().getProviderId()));
        assertNotNull(projectService.getById(pid));
        assertTrue(task(pid, "普通任务") > 0);
        // 手动粘贴始终可用
        assertTrue(new ManualPasteProvider().isAvailable());
    }

    // ===== 验收 2：手动粘贴模式独立工作 =====
    @Test
    void manualPasteWorksStandalone() throws Exception {
        ManualPasteProvider p = new ManualPasteProvider();
        assertFalse(p.requiresApiKey());
        assertTrue(p.isAvailable());
        String result = p.generate("粘贴的 AI 对话内容", List.of());
        assertEquals("粘贴的 AI 对话内容", result);
        // 带附件时追加附件文本
        AIFileRef f = new AIFileRef("a.md", "a.md", "md", 10, "附件正文");
        assertTrue(p.generate("对话", List.of(f)).contains("附件正文"));
    }

    // ===== 验收 3/在线：在线 Provider 无 Key 时明确报错，不自动重试 =====
    @Test
    void onlineProviderFailsClearlyWithoutKey() throws Exception {
        AIProviderConfig cfg = new AIProviderConfig();
        cfg.setProviderId("p1");
        var online = new com.localprojecthub.ai.OnlineApiProvider(cfg, keyStore);
        assertFalse(online.isAvailable());
        AIException ex = assertThrows(AIException.class,
                () -> online.generate("hello", List.of()));
        assertTrue(ex.getMessage().contains("API Key"));
    }

    // ===== 验收 4：AI 生成内容必须预览+确认才能保存为正式开发日志 =====
    @Test
    void aiContentRequiresConfirmationToSaveLog() throws Exception {
        long pid = project("确认项目");
        var draft = collaborationService.organize(
                "【AI 工具】ChatGPT\n【协作任务】设计数据库\n【AI 完成内容】给出表结构\n【开发过程摘要】完成建模");
        assertEquals("ChatGPT", draft.getToolName());
        // 未确认时拒绝保存
        assertThrows(AIException.class,
                () -> collaborationService.saveAsDevelopmentLog(pid, draft, false));
        int before = countTable("development_logs");
        // 确认后保存
        long id = collaborationService.saveAsDevelopmentLog(pid, draft, true);
        assertEquals(before + 1, countTable("development_logs"));
        DevelopmentLog savedLog = null;
        for (DevelopmentLog l : new com.localprojecthub.dao.DevelopmentLogDao(db).findByProject(pid)) {
            if (l.getId() == id) savedLog = l;
        }
        assertNotNull(savedLog);
        assertEquals(SourceType.AI_ASSISTED, savedLog.getSourceType());
    }

    // ===== 验收 6/7：AI 不能未经确认修改正式任务/进度；生成方案≠任务完成 =====
    @Test
    void aiCannotModifyTasksWithoutConfirmation() throws Exception {
        long pid = project("任务保护项目");
        long tid = task(pid, "待办任务");
        AISuggestion s = new AISuggestion();
        s.setProjectId(pid);
        s.setSuggestionType(SuggestionType.NEXT_TASK);
        s.setTitle("AI 建议任务");
        s.setContent("建议内容");
        long sid = suggestionService.create(s);

        int tasksBefore = countTable("tasks");
        // 未确认：拒绝转正式任务
        assertThrows(AIException.class, () -> suggestionService.acceptAsTask(sid, false, null));
        assertEquals(tasksBefore, countTable("tasks"));
        // 任务状态未被 AI 改变
        assertEquals(TaskStatus.TODO, taskService.getById(tid).getStatus());
        // 用户确认后才创建正式任务，且新任务为待办、不改变原进度
        long newTaskId = suggestionService.acceptAsTask(sid, true, "用户核对后的标题");
        assertTrue(newTaskId > 0);
        assertEquals(TaskStatus.TODO, taskService.getById(newTaskId).getStatus());
        assertEquals(SuggestionStatus.ACCEPTED, suggestionService.getById(sid).getStatus());
        assertEquals(Long.valueOf(newTaskId), suggestionDao.findById(sid).getRelatedTaskId());
    }

    // ===== 验收 5：建议三态 + 正式任务关联 =====
    @Test
    void suggestionThreeStatesAndTaskLink() throws Exception {
        long pid = project("三态项目");
        AISuggestion s = new AISuggestion();
        s.setProjectId(pid);
        s.setSuggestionType(SuggestionType.RISK);
        s.setTitle("风险建议");
        s.setContent("风险内容");
        long sid = suggestionService.create(s);
        assertEquals(SuggestionStatus.PENDING, suggestionDao.findById(sid).getStatus());

        assertTrue(suggestionService.ignore(sid));
        assertEquals(SuggestionStatus.IGNORED, suggestionDao.findById(sid).getStatus());
        assertTrue(suggestionService.accept(sid));
        assertEquals(SuggestionStatus.ACCEPTED, suggestionDao.findById(sid).getStatus());
        assertNotNull(suggestionDao.findById(sid).getProcessedAt());
    }

    // ===== 本地规则生成建议（无 API Key 可用） =====
    @Test
    void localRuleGeneratesSuggestions() throws Exception {
        long pid = project("本地规则项目");
        int n = suggestionService.generateNextTaskSuggestions();
        assertTrue(n >= 1);
        List<AISuggestion> pending = suggestionDao.findByProjectAndStatus(pid, SuggestionStatus.PENDING);
        assertEquals(1, pending.size());
        assertEquals(SuggestionType.NEXT_TASK, pending.get(0).getSuggestionType());

        AISuggestion prog = suggestionService.generateProgressAnalysis(pid);
        assertTrue(prog.getContent().contains("有效任务"));
    }

    // ===== 项目总结：生成候选需确认保存 + 历史版本 =====
    @Test
    void summaryRequiresConfirmationAndKeepsVersions() throws Exception {
        long pid = project("总结项目");
        task(pid, "任务一");
        ProjectSummary draft = summaryService.draftStageSummary(pid);
        assertEquals(SummaryType.STAGE, draft.getSummaryType());
        assertTrue(draft.isAiGenerated());
        assertTrue(draft.getContent().contains("完成情况"));

        assertThrows(AIException.class, () -> summaryService.save(draft, false));
        assertEquals(0, countTable("project_summaries"));

        long sid = summaryService.save(draft, true);
        assertEquals(1, countTable("project_summaries"));
        assertEquals(1, versionDao.findBySummary(sid).size());

        // 更新并追加版本
        ProjectSummary saved = summaryDao.findById(sid);
        saved.setContent("用户修订后的总结内容");
        assertTrue(summaryService.update(saved, true));
        assertEquals(2, versionDao.findBySummary(sid).size());
    }

    // ===== 时间线纳入 AI 协作与项目总结事件 =====
    @Test
    void timelineIncludesAiEvents() throws Exception {
        long pid = project("时间线项目");
        // AI 协作记录（直接入库模拟已确认数据）
        AICollaboration c = new AICollaboration();
        c.setProjectId(pid);
        c.setTaskDescription("AI 协作任务");
        c.setVerificationStatus(VerificationStatus.PASSED);
        collaborationDao.insert(c);
        // 项目总结
        ProjectSummary draft = summaryService.draftStageSummary(pid);
        summaryService.save(draft, true);

        List<TimelineEvent> events = timelineService.build(pid);
        assertTrue(events.stream().anyMatch(e -> e.getSource() == TimelineEvent.Source.AI_COLLABORATION));
        assertTrue(events.stream().anyMatch(e -> e.getSource() == TimelineEvent.Source.PROJECT_SUMMARY));
    }

    // ===== 验证状态保护：AI 生成 ≠ 任务完成 =====
    @Test
    void verificationStatusProtectsTaskCompletion() throws Exception {
        long pid = project("验证项目");
        AICollaboration c = new AICollaboration();
        c.setProjectId(pid);
        c.setTaskDescription("待验证协作");
        long cid = collaborationService.create(c);
        assertEquals(VerificationStatus.PENDING, collaborationService.getById(cid).getVerificationStatus());
        assertTrue(collaborationService.verify(cid, VerificationStatus.PASSED, "用户已验证"));
        assertEquals(VerificationStatus.PASSED, collaborationService.getById(cid).getVerificationStatus());
    }

    // ===== 发送前预览包含内容/服务商/文件信息 =====
    @Test
    void previewShowsContentProviderAndFiles() throws Exception {
        assistantService.setPreferredProvider(AIProviderType.MANUAL_PASTE);
        AIFileRef f = new AIFileRef("/tmp/a.md", "a.md", "md", 100, "内容");
        AIRequestPreview preview = assistantService.buildPreview("发送内容", List.of(f));
        String text = preview.asText();
        assertTrue(text.contains("目标服务商"));
        assertTrue(text.contains("发送内容"));
        assertTrue(text.contains("a.md"));
    }

    // ===== 配置持久化（非敏感）与 API Key 分离 =====
    @Test
    void configPersistedWithoutApiKey() throws Exception {
        AIProviderConfig cfg = assistantService.loadConfig();
        cfg.setBaseUrl("https://example.com/v1");
        cfg.setModel("test-model");
        assistantService.saveConfig(cfg);
        AIProviderConfig loaded = assistantService.loadConfig();
        assertEquals("https://example.com/v1", loaded.getBaseUrl());
        assertEquals("test-model", loaded.getModel());
        // API Key 走独立存储，不写入 app_settings
        assistantService.saveApiKey("p1", "secret-key");
        assertTrue(assistantService.hasApiKey("p1"));
        String settings = scalar("SELECT group_concat(setting_value) FROM app_settings");
        assertFalse(settings != null && settings.contains("secret-key"));
    }

    private int countTable(String table) throws Exception {
        return (int) countRows(table);
    }
}
