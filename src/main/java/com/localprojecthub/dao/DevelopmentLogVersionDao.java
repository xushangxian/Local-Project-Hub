package com.localprojecthub.dao;

import com.localprojecthub.database.DatabaseManager;
import com.localprojecthub.model.DevelopmentLogVersion;
import com.localprojecthub.model.enums.LogType;
import com.localprojecthub.model.enums.SourceType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 开发日志历史版本 DAO（数据库设计文档 4.19、2.7）。
 *
 * <p>每次正式修改日志前保存旧版本，version_no 递增；删除与恢复日志不清除历史版本。</p>
 */
public class DevelopmentLogVersionDao extends BaseDao<DevelopmentLogVersion> {

    private static final Logger log = LoggerFactory.getLogger(DevelopmentLogVersionDao.class);
    private static final DateTimeFormatter TS = DateTimeFormatter.ISO_LOCAL_DATE_TIME;
    private static final String COLUMNS =
            "id, log_id, title, content, log_type, source_type, recorded_at, version_no, created_at";

    public DevelopmentLogVersionDao(DatabaseManager db) {
        super(db, log);
    }

    /** 查询某日志当前最大版本号。 */
    public int maxVersionOn(Connection conn, long logId) {
        List<Integer> v = queryListOn(conn, "SELECT MAX(version_no) AS v FROM development_log_versions WHERE log_id=?",
                rs -> rs.getInt("v"), logId);
        return (v.isEmpty() || v.get(0) == 0) ? 0 : v.get(0);
    }

    /** 事务内保存一个历史版本。 */
    public long insertOn(Connection conn, DevelopmentLogVersion version) {
        String now = TS.format(LocalDateTime.now());
        long id = executeInsertOn(conn,
                "INSERT INTO development_log_versions " +
                        "(log_id, title, content, log_type, source_type, recorded_at, version_no, created_at) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                version.getLogId(), version.getTitle(), version.getContent(),
                version.getLogType() == null ? null : version.getLogType().name(),
                version.getSourceType() == null ? null : version.getSourceType().name(),
                version.getRecordedAt(), version.getVersionNo(), now);
        version.setId(id);
        version.setCreatedAt(now);
        return id;
    }

    /** 某日志的历史版本，按版本号升序。 */
    public List<DevelopmentLogVersion> findByLog(long logId) {
        return queryList("SELECT " + COLUMNS + " FROM development_log_versions WHERE log_id=? " +
                "ORDER BY version_no ASC", this::mapRow, logId);
    }

    public DevelopmentLogVersion findById(long id) {
        return queryOne("SELECT " + COLUMNS + " FROM development_log_versions WHERE id=?", this::mapRow, id);
    }

    private DevelopmentLogVersion mapRow(ResultSet rs) throws SQLException {
        DevelopmentLogVersion v = new DevelopmentLogVersion();
        v.setId(rs.getLong("id"));
        v.setLogId(rs.getLong("log_id"));
        v.setTitle(rs.getString("title"));
        v.setContent(rs.getString("content"));
        String lt = rs.getString("log_type");
        v.setLogType(lt == null ? null : LogType.from(lt));
        String st = rs.getString("source_type");
        v.setSourceType(st == null ? null : SourceType.from(st));
        v.setRecordedAt(rs.getString("recorded_at"));
        v.setVersionNo(rs.getInt("version_no"));
        v.setCreatedAt(rs.getString("created_at"));
        return v;
    }
}
