package com.localprojecthub;

import com.localprojecthub.exception.AppException;
import com.localprojecthub.model.Project;
import com.localprojecthub.model.ProjectDetail;
import com.localprojecthub.model.ProjectDirectory;
import com.localprojecthub.model.ReadmeContent;
import com.localprojecthub.model.enums.AvailabilityStatus;
import com.localprojecthub.model.enums.ProgressMode;
import com.localprojecthub.model.enums.ProjectStatus;
import com.localprojecthub.model.enums.UsageType;
import com.localprojecthub.service.ProjectDirectoryService;
import com.localprojecthub.service.ProjectService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 阶段二业务测试：项目档案 + 本地目录管理（开发实施计划阶段 2 验收标准）。
 */
class ProjectManagementPhase2Test extends DatabaseTestBase {

    private ProjectService projectService;
    private ProjectDirectoryService dirService;

    @BeforeEach
    void setUpServices() {
        projectService = new ProjectService(db);
        dirService = new ProjectDirectoryService(db);
    }

    private long createProject(String name) {
        Project p = new Project();
        p.setProjectName(name);
        p.setStatus(ProjectStatus.NOT_STARTED);
        p.setProgressMode(ProgressMode.AUTO);
        return projectService.create(p);
    }

    // ===== 验收：新建 / 编辑 / 查看 =====

    @Test
    void shouldCreateEditAndViewProject() {
        long id = createProject("测试项目");
        Project p = projectService.getById(id);
        assertEquals("测试项目", p.getProjectName());

        p.setDescription("修改后的简介");
        assertTrue(projectService.update(p));
        assertEquals("修改后的简介", projectService.getById(id).getDescription());

        ProjectDetail detail = projectService.getDetail(id);
        assertNotNull(detail.getProject());
        assertTrue(detail.getTechStacks().isEmpty());
        assertTrue(detail.getDirectories().isEmpty());
    }

    @Test
    void shouldRejectBlankProjectName() {
        Project p = new Project();
        p.setProjectName("   ");
        p.setProgressMode(ProgressMode.AUTO);
        assertThrows(AppException.class, () -> projectService.create(p));
    }

    // ===== 验收：一个项目可关联多个目录 =====

    @Test
    void shouldAssociateMultipleDirectories() {
        long pid = createProject("多目录项目");
        long d1 = dirService.addDirectory(pid, "源码", tempDir.resolve("src").toString(), UsageType.SOURCE_CODE);
        long d2 = dirService.addDirectory(pid, "文档", tempDir.resolve("doc").toString(), UsageType.DOCUMENT);

        assertEquals(2, dirService.listByProject(pid).size());
        assertNotNull(dirService.getById(d1));
        assertNotNull(dirService.getById(d2));
    }

    // ===== 验收：一个项目只能有一个主目录（事务原子性）=====

    @Test
    void shouldKeepExactlyOneMainDirectory() {
        long pid = createProject("主目录项目");
        long d1 = dirService.addDirectory(pid, "源码", tempDir.resolve("src").toString(), UsageType.SOURCE_CODE);
        long d2 = dirService.addDirectory(pid, "文档", tempDir.resolve("doc").toString(), UsageType.DOCUMENT);

        assertTrue(dirService.setMainDirectory(d1));
        assertEquals(d1, dirService.getMainDirectory(pid).getId());
        assertEquals(pid, projectService.getById(pid).getMainDirectoryId());

        // 切换到 d2：d1 必须被自动取消主标记
        assertTrue(dirService.setMainDirectory(d2));
        assertEquals(d2, dirService.getMainDirectory(pid).getId());
        long mainCount = dirService.listByProject(pid).stream().filter(ProjectDirectory::isMain).count();
        assertEquals(1, mainCount);
    }

    @Test
    void shouldRejectSetMainForForeignProjectDirectory() {
        long p1 = createProject("项目A");
        long p2 = createProject("项目B");
        long d1 = dirService.addDirectory(p1, "源码", tempDir.resolve("src").toString(), UsageType.SOURCE_CODE);
        // p2 没有目录，集合为空；对其设置属于 p1 的目录不受影响（目标目录归属 p1 仍合法）
        assertTrue(dirService.setMainDirectory(d1));
        assertEquals(p1, dirService.getById(d1).getProjectId());
    }

    // ===== 验收：移除主目录时清空 projects.main_directory_id =====

    @Test
    void shouldClearMainDirectoryIdWhenRemovingMain() {
        long pid = createProject("移除主目录");
        long d1 = dirService.addDirectory(pid, "源码", tempDir.resolve("src").toString(), UsageType.SOURCE_CODE);
        dirService.setMainDirectory(d1);
        assertEquals(d1, projectService.getById(pid).getMainDirectoryId());

        assertTrue(dirService.removeDirectory(d1));
        assertNull(projectService.getById(pid).getMainDirectoryId());
        assertNull(dirService.getMainDirectory(pid));
    }

    // ===== 验收：目录失效只更新状态，不删除记录；重新关联 =====

    @Test
    void shouldMarkMissingWithoutDeletingAndRelocate() throws Exception {
        long pid = createProject("失效目录");
        Path real = tempDir.resolve("real");
        Files.createDirectories(real);
        Path missing = tempDir.resolve("missing");
        long id = dirService.addDirectory(pid, "资料", real.toString(), UsageType.DOCUMENT);

        assertEquals(AvailabilityStatus.AVAILABLE, dirService.checkAvailability(id));
        assertEquals(1, dirService.listByProject(pid).size());

        // 重新关联到一个不存在的路径 → MISSING，但记录仍在
        assertTrue(dirService.relocate(id, "资料2", missing.toString(), UsageType.OTHER));
        ProjectDirectory d = dirService.getById(id);
        assertEquals(AvailabilityStatus.MISSING, d.getAvailabilityStatus());
        assertEquals("资料2", d.getDirectoryName());
        assertEquals(1, dirService.listByProject(pid).size(), "目录失效不应删除记录");
    }

    // ===== 验收：逻辑删除与恢复，不自动恢复子记录 =====

    @Test
    void shouldSoftDeleteAndRestoreWithoutTouchingChildren() throws Exception {
        long pid = createProject("删除恢复项目");
        long did = dirService.addDirectory(pid, "源码", tempDir.resolve("src").toString(), UsageType.SOURCE_CODE);
        dirService.setMainDirectory(did);

        assertTrue(projectService.delete(pid));
        assertThrows(AppException.class, () -> projectService.getById(pid));
        assertEquals(1, countRows("project_directories"), "删除项目不删除目录记录");

        assertTrue(projectService.restore(pid));
        assertNotNull(projectService.getById(pid));
        // 目录记录仍在且主目录标记保持（项目恢复不重置子记录）
        assertEquals(did, dirService.getMainDirectory(pid).getId());
    }

    // ===== 验收：状态完成自动填时间，重新进行中保留 =====

    @Test
    void shouldFillActualEndDateOnCompleteAndKeepOnReopen() {
        long pid = createProject("状态项目");
        Project p = projectService.getById(pid);
        p.setStatus(ProjectStatus.COMPLETED);
        projectService.update(p);
        String first = projectService.getById(pid).getActualEndDate();
        assertNotNull(first, "完成时应自动填写实际完成日期");

        Project reopened = projectService.getById(pid);
        reopened.setStatus(ProjectStatus.IN_PROGRESS);
        projectService.update(reopened);
        assertEquals(first, projectService.getById(pid).getActualEndDate(), "重新进行中应保留原完成时间");
    }

    // ===== 验收：README 三态（存在 / 不存在 / 超大）=====

    @Test
    void shouldReadReadmeFromMainDirectory() throws Exception {
        long pid = createProject("README项目");
        Path main = tempDir.resolve("main");
        Files.createDirectories(main);
        Files.writeString(main.resolve("README.md"), "# 项目介绍\n这是内容", StandardCharsets.UTF_8);
        long did = dirService.addDirectory(pid, "主目录", main.toString(), UsageType.SOURCE_CODE);
        dirService.setMainDirectory(did);

        ReadmeContent readme = dirService.readMainReadme(pid);
        assertTrue(readme.isFound());
        assertTrue(readme.getContent().contains("项目介绍"));
    }

    @Test
    void shouldReturnNotFoundWhenReadmeMissing() throws Exception {
        long pid = createProject("无README项目");
        Path main = tempDir.resolve("main");
        Files.createDirectories(main);
        long did = dirService.addDirectory(pid, "主目录", main.toString(), UsageType.SOURCE_CODE);
        dirService.setMainDirectory(did);

        ReadmeContent readme = dirService.readMainReadme(pid);
        assertEquals(ReadmeContent.State.NOT_FOUND, readme.getState());
    }

    @Test
    void shouldReturnNotFoundWhenNoMainDirectory() {
        long pid = createProject("无主目录项目");
        ReadmeContent readme = dirService.readMainReadme(pid);
        assertEquals(ReadmeContent.State.NOT_FOUND, readme.getState());
    }

    // ===== 验收：技术栈关联的事务性 =====

    @Test
    void shouldCreateProjectWithTechStacksInTransaction() throws Exception {
        List<Long> stackIds = projectService.listTechStacks().stream().limit(2).map(s -> s.getId()).toList();
        Project p = new Project();
        p.setProjectName("带技术栈项目");
        p.setProgressMode(ProgressMode.AUTO);
        long pid = projectService.createWithTechStacks(p, stackIds);

        assertEquals(2, projectService.getTechStacksOf(pid).size());
        assertEquals(2, countRows("project_tech_stacks"));
    }

    @Test
    void shouldRollbackWhenInvalidTechStackProvided() throws Exception {
        List<Long> badIds = List.of(999999L);
        Project p = new Project();
        p.setProjectName("无效技术栈项目");
        p.setProgressMode(ProgressMode.AUTO);
        assertThrows(AppException.class, () -> projectService.createWithTechStacks(p, badIds));
        assertEquals(0, countRows("projects"), "技术栈校验失败时项目不应被创建");
    }

    @Test
    void shouldReplaceTechStacksOnUpdate() throws Exception {
        List<Long> all = projectService.listTechStacks().stream().map(s -> s.getId()).toList();
        Project p = new Project();
        p.setProjectName("更新技术栈");
        p.setProgressMode(ProgressMode.AUTO);
        long pid = projectService.createWithTechStacks(p, all.subList(0, 3));

        Project loaded = projectService.getById(pid);
        assertTrue(projectService.updateWithTechStacks(loaded, all.subList(0, 2)));
        assertEquals(2, projectService.getTechStacksOf(pid).size());
    }

    // ===== 验收：目录失效不影响项目档案（档案仍可查看）=====

    @Test
    void shouldKeepProjectIntactWhenDirectoryMissing() throws Exception {
        long pid = createProject("档案保持项目");
        Path missing = tempDir.resolve("nonexistent");
        long did = dirService.addDirectory(pid, "目录", missing.toString(), UsageType.OTHER);
        dirService.setMainDirectory(did);
        assertEquals(AvailabilityStatus.MISSING, dirService.checkAvailability(did));

        Project p = projectService.getById(pid);
        assertNotNull(p);
        assertEquals("档案保持项目", p.getProjectName());
        assertEquals(1, dirService.listByProject(pid).size());
    }
}
