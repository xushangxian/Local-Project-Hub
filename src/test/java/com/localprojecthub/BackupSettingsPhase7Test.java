package com.localprojecthub;

import com.localprojecthub.dao.AppSettingDao;
import com.localprojecthub.dao.ProjectSummaryVersionDao;
import com.localprojecthub.exception.BackupException;
import com.localprojecthub.model.BackupInfo;
import com.localprojecthub.model.Project;
import com.localprojecthub.model.ProjectSummary;
import com.localprojecthub.model.enums.ProgressMode;
import com.localprojecthub.model.enums.ProjectStatus;
import com.localprojecthub.model.enums.SummaryType;
import com.localprojecthub.service.BackupService;
import com.localprojecthub.service.ProjectService;
import com.localprojecthub.service.ProjectSummaryService;
import com.localprojecthub.service.SettingsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 阶段七业务测试：项目总结、备份恢复与系统设置（8 条验收标准）。
 */
class BackupSettingsPhase7Test extends DatabaseTestBase {

    private AppSettingDao settingDao;
    private Path backupDir;
    private BackupService backupService;
    private ProjectService projectService;
    private ProjectSummaryService summaryService;
    private ProjectSummaryVersionDao versionDao;

    @BeforeEach
    void setUpServices() throws Exception {
        settingDao = new AppSettingDao(db);
        backupDir = tempDir.resolve("backups");
        Files.createDirectories(backupDir);
        backupService = new BackupService(db, settingDao, backupDir);
        projectService = new ProjectService(db);
        summaryService = new ProjectSummaryService(db);
        versionDao = new ProjectSummaryVersionDao(db);
    }

    private long project(String name) {
        Project p = new Project();
        p.setProjectName(name);
        p.setDescription("测试");
        p.setStatus(ProjectStatus.IN_PROGRESS);
        p.setProgressMode(ProgressMode.AUTO);
        return projectService.create(p);
    }

    private int countTable(String table) throws Exception {
        return (int) countRows(table);
    }

    // ===== 验收 1：独立创建编辑总结；每次正式保存建版本 =====
    @Test
    void summaryManualCreateEditAndVersions() throws Exception {
        long pid = project("总结项目");
        ProjectSummary s = new ProjectSummary();
        s.setProjectId(pid);
        s.setSummaryType(SummaryType.STAGE);
        s.setAiGenerated(false);
        s.setBackground("背景");
        s.setTechnologyStack("Java");
        s.setCoreFeatures("功能");
        s.setDevelopmentProcess("过程");
        s.setProblemsSolutions("问题与方案");
        s.setFinalResult("成果");
        s.setPersonalReflection("收获");
        s.setContent("完整总结内容");
        long sid = summaryService.save(s, true);

        assertEquals(1, countTable("project_summaries"));
        assertEquals(1, versionDao.findBySummary(sid).size());

        ProjectSummary cur = summaryService.getById(sid);
        cur.setContent("修订后的内容");
        assertTrue(summaryService.update(cur, true));
        assertEquals(2, versionDao.findBySummary(sid).size());
    }

    // ===== 验收 1b/2：AI 草稿不建版本，辅助整理内容来自开发记录 =====
    @Test
    void aiDraftDoesNotCreateVersionUntilSaved() throws Exception {
        long pid = project("草稿项目");
        ProjectSummary draft = summaryService.draftStageSummary(pid);
        assertTrue(draft.isAiGenerated());
        assertTrue(draft.getContent().contains("完成情况"));
        // 草稿未正式保存：不落库、不建版本
        assertEquals(0, countTable("project_summaries"));
        assertEquals(0, countTable("project_summary_versions"));
        // AI 项目介绍草稿
        ProjectSummary intro = summaryService.draftProjectIntro(pid);
        assertTrue(intro.isAiGenerated());
        assertEquals(0, countTable("project_summaries"));
    }

    // ===== 验收 3：手动创建数据库备份 =====
    @Test
    void manualBackupCreatesValidContainer() throws Exception {
        BackupService.BackupResult r = backupService.createBackup(false, "测试手动备份");
        assertTrue(r.created);
        assertTrue(r.info.isValid());
        assertTrue(r.info.getFileName().endsWith(".zip"));
        assertTrue(r.info.getSchemaVersion() >= 1);
        try (ZipFile zf = new ZipFile(r.info.getPath().toFile())) {
            assertNotNull(zf.getEntry("database.db"));
            assertNotNull(zf.getEntry("manifest.json"));
            assertNotNull(zf.getEntry("checksum.sha256"));
        }
    }

    // ===== 验收 4：自动备份按规则执行（每天最多一次） =====
    @Test
    void autoBackupOncePerDay() throws Exception {
        BackupService.BackupResult first = backupService.checkAutoBackupOnStartup();
        assertTrue(first.created);
        BackupService.BackupResult second = backupService.checkAutoBackupOnStartup();
        assertFalse(second.created);
        long autoCount = backupService.listBackups().stream()
                .filter(b -> b.getBackupType() == BackupInfo.BackupType.AUTO).count();
        assertEquals(1, autoCount);
    }

    // ===== 验收 5：从有效备份恢复数据库 =====
    @Test
    void restoreFromValidBackup() throws Exception {
        long keepId = project("备份前项目");
        BackupService.BackupResult b = backupService.createBackup(false, "恢复测试基线");
        String backupName = b.info.getFileName();

        project("备份后新增项目");
        assertEquals(2, countTable("projects"));

        // 恢复（用户已确认）
        backupService.restore(backupName, true);

        // 恢复后单例重新初始化到同一路径，db 引用仍有效
        assertNotNull(projectService.getById(keepId));
        assertEquals(1, countRows2("projects"));
    }

    private long countRows2(String table) throws Exception {
        try (java.sql.Connection c = db.getConnection();
             java.sql.Statement s = c.createStatement();
             java.sql.ResultSet rs = s.executeQuery("SELECT COUNT(*) FROM " + table + " WHERE is_deleted=0")) {
            return rs.next() ? rs.getLong(1) : 0;
        }
    }

    // ===== 验收 6：恢复前必须确认 =====
    @Test
    void restoreRequiresConfirmation() throws Exception {
        BackupService.BackupResult b = backupService.createBackup(false, "确认测试");
        assertThrows(BackupException.class, () -> backupService.restore(b.info.getFileName(), false));
    }

    // ===== 验收 7：备份失败提示（损坏备份校验失败） =====
    @Test
    void invalidBackupFailsClearly() throws Exception {
        BackupService.BackupResult b = backupService.createBackup(false, "完好备份");
        Files.writeString(b.info.getPath(), "corrupted");
        assertFalse(backupService.verifyBackup(b.info.getFileName()));
        assertThrows(BackupException.class, () -> backupService.restore(b.info.getFileName(), true));
    }

    // ===== 验收 8：备份管理不删源代码/外部资料 =====
    @Test
    void backupDoesNotTouchSourceOrExternalFiles() throws Exception {
        BackupService.BackupResult b = backupService.createBackup(false, "范围测试");
        // 在备份目录外创建一个"外部资料"文件模拟
        Path external = tempDir.resolve("external_doc.md");
        Files.writeString(external, "外部资料内容");
        backupService.deleteBackup(b.info.getFileName());
        assertFalse(Files.exists(b.info.getPath()));
        // 外部资料未受影响
        assertTrue(Files.exists(external));
        assertEquals("外部资料内容", Files.readString(external));
    }

    // ===== 设置读写与 API Key 状态 =====
    @Test
    void settingsPersistAndApiKeyState() throws Exception {
        SettingsService settings = new SettingsService(db, settingDao,
                new com.localprojecthub.ai.InMemoryApiKeyStore());
        assertTrue(settings.isAutoBackupEnabled());
        settings.setAutoBackupEnabled(false);
        assertFalse(new SettingsService(db, settingDao,
                new com.localprojecthub.ai.InMemoryApiKeyStore()).isAutoBackupEnabled());
        settings.setDefaultProjectView("TABLE");
        assertEquals("TABLE", settings.getDefaultProjectView());
        assertNotNull(settings.dataDir());
        assertFalse(settings.isApiKeyConfigured()); // 未配置 Key
    }

    // ===== 总结版本链：正式保存建版本，AI 草稿不建版本 =====
    @Test
    void summaryVersionsOnlyOnFormalSave() throws Exception {
        long pid = project("总结版本项目");
        ProjectSummary draft = summaryService.draftStageSummary(pid);
        assertTrue(draft.isAiGenerated());
        assertEquals(0, countTable("project_summaries"));
        assertEquals(0, countTable("project_summary_versions"));

        long id = summaryService.save(draft, true);
        assertEquals(1, countTable("project_summary_versions"));

        ProjectSummary s = summaryService.getById(id);
        s.setContent("第二次正式内容");
        summaryService.update(s, true);
        assertEquals(2, countTable("project_summary_versions"));
    }
}
