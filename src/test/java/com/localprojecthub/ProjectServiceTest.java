package com.localprojecthub;

import com.localprojecthub.exception.AppException;
import com.localprojecthub.exception.DatabaseException;
import com.localprojecthub.model.Project;
import com.localprojecthub.model.enums.ProgressMode;
import com.localprojecthub.model.enums.ProjectStatus;
import com.localprojecthub.service.ProgressService;
import com.localprojecthub.service.ProjectService;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

import static org.junit.jupiter.api.Assertions.*;

/** 验证 DAO/Service CRUD、逻辑删除、事务回滚、进度计算与持久化。 */
class ProjectServiceTest extends DatabaseTestBase {

    private ProjectService service() {
        return new ProjectService(db);
    }

    private Project sample(String name) {
        Project p = new Project();
        p.setProjectName(name);
        p.setStatus(ProjectStatus.NOT_STARTED);
        p.setProgressMode(ProgressMode.AUTO);
        return p;
    }

    @Test
    void shouldCreateAndReadProject() {
        ProjectService svc = service();
        long id = svc.create(sample("测试项目"));
        assertTrue(id > 0, "应返回生成的主键");

        Project loaded = svc.getById(id);
        assertEquals("测试项目", loaded.getProjectName());
        assertEquals(ProjectStatus.NOT_STARTED, loaded.getStatus());
        assertFalse(loaded.isDeleted());
        assertNotNull(loaded.getCreatedAt());
        assertTrue(loaded.getCreatedAt().contains("T"), "时间应为 ISO 8601 格式");
    }

    @Test
    void shouldUpdateProject() {
        ProjectService svc = service();
        long id = svc.create(sample("原名"));
        Project p = svc.getById(id);
        p.setProjectName("新名");
        p.setStatus(ProjectStatus.IN_PROGRESS);
        assertTrue(svc.update(p));
        assertEquals("新名", svc.getById(id).getProjectName());
        assertEquals(ProjectStatus.IN_PROGRESS, svc.getById(id).getStatus());
    }

    @Test
    void shouldListAndFilterProjects() {
        ProjectService svc = service();
        svc.create(sample("项目A"));
        long id2 = svc.create(sample("项目B"));
        Project b = svc.getById(id2);
        b.setStatus(ProjectStatus.COMPLETED);
        svc.update(b);

        assertEquals(2, svc.listAll().size());
        assertEquals(1, svc.listByStatus(ProjectStatus.COMPLETED).size());
    }

    @Test
    void shouldAutoFillCompletionDateWhenCompleted() {
        ProjectService svc = service();
        Project p = sample("完成测试");
        p.setStatus(ProjectStatus.COMPLETED);
        long id = svc.create(p);
        assertNotNull(svc.getById(id).getActualEndDate(), "状态为完成时自动填写实际完成日期");
    }

    @Test
    void shouldSoftDeleteAndRestore() throws Exception {
        ProjectService svc = service();
        long id = svc.create(sample("删除恢复测试"));
        assertTrue(svc.delete(id));
        assertThrows(AppException.class, () -> svc.getById(id), "逻辑删除后普通查询应不可见");
        assertEquals(0, svc.listAll().size());
        assertEquals(1L, countRows("projects"), "逻辑删除不物理删除记录");

        assertTrue(svc.restore(id));
        assertEquals("删除恢复测试", svc.getById(id).getProjectName());
    }

    @Test
    void shouldRejectBlankName() {
        assertThrows(AppException.class, () -> service().create(sample("   ")));
    }

    @Test
    void shouldRollbackTransactionOnFailure() throws Exception {
        assertThrows(DatabaseException.class, () -> db.<Integer>inTransaction(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO projects (project_name, status, progress_mode, created_at, updated_at) VALUES (?,?,?,?,?)")) {
                ps.setString(1, "事务内项目");
                ps.setString(2, "NOT_STARTED");
                ps.setString(3, "AUTO");
                ps.setString(4, "t");
                ps.setString(5, "t");
                ps.executeUpdate();
            }
            throw new DatabaseException("人为失败，触发回滚");
        }));
        assertEquals(0L, countRows("projects"), "事务失败后不应留下脏数据");
    }

    @Test
    void shouldCommitTransactionOnSuccess() throws Exception {
        db.<Integer>inTransaction(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO projects (project_name, status, progress_mode, created_at, updated_at) VALUES (?,?,?,?,?)")) {
                ps.setString(1, "事务成功项目");
                ps.setString(2, "NOT_STARTED");
                ps.setString(3, "AUTO");
                ps.setString(4, "t");
                ps.setString(5, "t");
                ps.executeUpdate();
            }
            return null;
        });
        assertEquals(1L, countRows("projects"));
    }

    @Test
    void shouldComputeProgressWithEqualWeight() throws Exception {
        ProjectService svc = service();
        long pid = svc.create(sample("进度测试"));
        insertTask(pid, "t1", "COMPLETED", false);
        insertTask(pid, "t2", "TODO", false);
        insertTask(pid, "t3", "CANCELLED", false);
        insertTask(pid, "t4", "COMPLETED", true);

        ProgressService progress = new ProgressService(db);
        assertEquals(50.0, progress.calculateAutoProgress(pid), 0.0001,
                "2 个有效任务中 1 个完成 = 50%");
        assertEquals(50, progress.displayPercent(50.0));
        assertEquals(50.0, Double.parseDouble(scalar("SELECT auto_progress FROM projects WHERE id=" + pid)), 0.0001,
                "触发器应自动写回进度");
    }

    @Test
    void shouldReturnZeroProgressWhenNoValidTasks() {
        ProjectService svc = service();
        long pid = svc.create(sample("空项目"));
        assertEquals(0.0, new ProgressService(db).calculateAutoProgress(pid));
    }

    @Test
    void shouldRetainDataAfterReinitialize() throws Exception {
        // 模拟应用关闭后重新启动：重新初始化同一数据库文件，数据应保留
        ProjectService svc = service();
        long id = svc.create(sample("重启保留数据"));

        resetManagerViaReflection();
        db = com.localprojecthub.database.DatabaseManager.getInstance();
        db.initialize(tempDbFile); // 已存在，应跳过建表、不覆盖数据

        assertEquals(1L, countRows("projects"), "重新启动不应重建数据库丢失数据");
        assertEquals("重启保留数据", service().getById(id).getProjectName());
        assertEquals("1", scalar("PRAGMA user_version"));
    }

    @Test
    void shouldPersistAfterReconnect() throws Exception {
        ProjectService svc = service();
        long id = svc.create(sample("持久化测试"));
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT project_name FROM projects WHERE id=?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                assertEquals("持久化测试", rs.getString(1));
            }
        }
    }

    private void insertTask(long projectId, String title, String status, boolean deleted) throws Exception {
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "INSERT INTO tasks (project_id, title, status, priority, is_deleted, created_at, updated_at) " +
                     "VALUES (?,?,?,?,?,strftime('%Y-%m-%dT%H:%M:%S','now'),strftime('%Y-%m-%dT%H:%M:%S','now'))")) {
            ps.setLong(1, projectId);
            ps.setString(2, title);
            ps.setString(3, status);
            ps.setString(4, "MEDIUM");
            ps.setInt(5, deleted ? 1 : 0);
            ps.executeUpdate();
        }
    }
}
