package com.localprojecthub.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.localprojecthub.config.AppPaths;
import com.localprojecthub.dao.AppSettingDao;
import com.localprojecthub.database.DatabaseManager;
import com.localprojecthub.exception.BackupException;
import com.localprojecthub.model.BackupInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * 备份与恢复服务（阶段七，SRS FR-BACKUP-001~009）。
 *
 * <p>备份容器为 ZIP：database.db + manifest.json + checksum.sha256，SHA-256 校验关键文件；
 * 创建时先 WAL checkpoint 保证一致快照，打包后重新校验，不完整备份不标记成功且失败不删已有备份。
 * 自动备份每天首次启动检查、每天最多一次、仅保留最近 30 份（手动/安全备份永久保留）。
 * 恢复采用临时恢复 + 完整性/版本校验 + 恢复前安全备份 + 原子替换（FR-BACKUP-009）。</p>
 */
public class BackupService {

    private static final Logger log = LoggerFactory.getLogger(BackupService.class);
    private static final DateTimeFormatter TS = DateTimeFormatter.ISO_LOCAL_DATE_TIME;
    private static final DateTimeFormatter FILE_TS = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");
    private static final int MAX_AUTO_BACKUPS = 30;
    private static final String KEY_LAST_AUTO_BACKUP_DATE = "backup.last_auto_date";
    private static final String DB_ENTRY = "database.db";
    private static final String MANIFEST_ENTRY = "manifest.json";
    private static final String CHECKSUM_ENTRY = "checksum.sha256";

    private final DatabaseManager db;
    private final AppSettingDao settingDao;
    private final Path backupDir;
    private final ObjectMapper mapper = new ObjectMapper();

    public BackupService(DatabaseManager db) {
        this(db, new AppSettingDao(db), AppPaths.backupsDir());
    }

    /** 可注入备份目录，便于测试使用临时目录。 */
    public BackupService(DatabaseManager db, AppSettingDao settingDao, Path backupDir) {
        this.db = db;
        this.settingDao = settingDao;
        this.backupDir = backupDir;
    }

    /** 备份结果。 */
    public static class BackupResult {
        public final BackupInfo info;
        public final boolean created;
        BackupResult(BackupInfo info, boolean created) { this.info = info; this.created = created; }
    }

    /**
     * 创建备份。
     *
     * @param auto true=自动备份（受每日一次与保留策略约束），false=手动备份（永久保留）
     */
    public BackupResult createBackup(boolean auto, String note) {
        try {
            Files.createDirectories(backupDir);
        } catch (IOException e) {
            throw new BackupException("创建备份目录失败: " + e.getMessage(), e);
        }

        // 一致性快照：WAL 归并
        db.checkpoint();

        String now = TS.format(LocalDateTime.now());
        String fileTs = FILE_TS.format(LocalDateTime.now());
        String type = auto ? BackupInfo.BackupType.AUTO.name()
                : (note != null && note.contains("恢复前") ? BackupInfo.BackupType.SAFETY.name()
                : BackupInfo.BackupType.MANUAL.name());
        String fileName = (auto ? "auto_" : "manual_") + fileTs + "_" + type.toLowerCase(Locale.ROOT) + ".zip";
        Path zipPath = backupDir.resolve(fileName);
        Path tmpZip = backupDir.resolve("." + fileName + ".tmp");

        Path sourceDb = db.getDatabasePath();
        if (sourceDb == null || !Files.exists(sourceDb)) {
            throw new BackupException("当前数据库文件不存在，无法备份");
        }
        int schemaVersion = DatabaseManager.readUserVersion(sourceDb);

        try {
            // 复制数据库到临时快照
            Path snapDb = backupDir.resolve("." + fileName + ".db.tmp");
            Files.copy(sourceDb, snapDb, StandardCopyOption.REPLACE_EXISTING);
            try {
                String dbHash = sha256(snapDb);

                // manifest.json
                ObjectNode manifest = mapper.createObjectNode();
                manifest.put("createdAt", now);
                manifest.put("schemaVersion", schemaVersion);
                manifest.put("backupType", type);
                manifest.put("databaseFile", DB_ENTRY);
                manifest.put("appVersion", "1.0.0-SNAPSHOT");
                manifest.put("sourceDatabase", sourceDb.getFileName().toString());
                byte[] manifestBytes = mapper.writerWithDefaultPrettyPrinter().writeValueAsBytes(manifest);
                String manifestHash = sha256(manifestBytes);

                // checksum.sha256
                StringBuilder checksum = new StringBuilder();
                checksum.append(dbHash).append("  ").append(DB_ENTRY).append("\n")
                        .append(manifestHash).append("  ").append(MANIFEST_ENTRY).append("\n");

                // 打包 ZIP
                try (OutputStream fos = Files.newOutputStream(tmpZip);
                     ZipOutputStream zos = new ZipOutputStream(fos)) {
                    addEntry(zos, DB_ENTRY, Files.readAllBytes(snapDb));
                    addEntry(zos, MANIFEST_ENTRY, manifestBytes);
                    addEntry(zos, CHECKSUM_ENTRY, checksum.toString().getBytes(StandardCharsets.UTF_8));
                }

                // 打包后校验：重新解压校验关键文件哈希（不完整备份不得标记成功）
                verifyZipContent(tmpZip);

                // 原子落盘为正式备份文件
                Files.move(tmpZip, zipPath, StandardCopyOption.REPLACE_EXISTING);

                BackupInfo info = parseBackup(zipPath);
                info.setNote(note);
                log.info("备份创建成功: {} ({}，版本 {})", fileName, type, schemaVersion);

                // 自动备份：记录日期并执行保留策略
                if (auto) {
                    settingDao.set(KEY_LAST_AUTO_BACKUP_DATE, LocalDate.now().toString());
                    pruneAutoBackups();
                }
                return new BackupResult(info, true);
            } finally {
                deleteQuietly(backupDir.resolve("." + fileName + ".db.tmp"));
            }
        } catch (BackupException e) {
            deleteQuietly(tmpZip);
            throw e;
        } catch (Exception e) {
            deleteQuietly(tmpZip);
            throw new BackupException("创建备份失败: " + e.getMessage(), e);
        }
    }

    /** 应用启动时调用：每天首次启动检查，每天最多一次自动备份。 */
    public BackupResult checkAutoBackupOnStartup() {
        String last = settingDao.get(KEY_LAST_AUTO_BACKUP_DATE);
        String today = LocalDate.now().toString();
        if (today.equals(last)) {
            log.debug("今日已执行过自动备份，跳过");
            return new BackupResult(null, false);
        }
        return createBackup(true, "每日自动备份");
    }

    /** 列出全部备份，按创建时间倒序。 */
    public List<BackupInfo> listBackups() {
        List<BackupInfo> result = new ArrayList<>();
        if (!Files.exists(backupDir)) {
            return result;
        }
        try (var stream = Files.list(backupDir)) {
            stream.filter(p -> p.getFileName().toString().endsWith(".zip"))
                    .forEach(p -> {
                        try {
                            result.add(parseBackup(p));
                        } catch (Exception e) {
                            BackupInfo bad = new BackupInfo();
                            bad.setFileName(p.getFileName().toString());
                            bad.setPath(p);
                            bad.setValid(false);
                            bad.setNote("备份文件无法解析: " + e.getMessage());
                            result.add(bad);
                        }
                    });
        } catch (IOException e) {
            throw new BackupException("列出备份失败: " + e.getMessage(), e);
        }
        result.sort(Comparator.comparing(BackupInfo::getCreatedAt,
                Comparator.nullsLast(Comparator.reverseOrder())));
        return result;
    }

    /** 重新校验指定备份的完整性，返回是否通过。 */
    public boolean verifyBackup(String fileName) {
        BackupInfo info = findBackup(fileName);
        try {
            verifyZipContent(info.getPath());
            return true;
        } catch (Exception e) {
            log.warn("备份校验失败 {}: {}", fileName, e.getMessage());
            return false;
        }
    }

    /**
     * 从备份恢复（FR-BACKUP-004/005/009）。
     *
     * @param fileName  备份文件名
     * @param confirmed 用户是否已明确确认恢复。false 时拒绝——恢复前必须确认。
     */
    public void restore(String fileName, boolean confirmed) {
        if (!confirmed) {
            throw new BackupException("未获用户确认，不能执行恢复");
        }
        BackupInfo info = findBackup(fileName);
        Path zipPath = info.getPath();

        // 1. 校验备份格式、清单、SHA-256
        try {
            verifyZipContent(zipPath);
        } catch (Exception e) {
            throw new BackupException("备份校验失败，未执行恢复: " + e.getMessage(), e);
        }

        Path manifestPath;
        Path dbPath;
        try {
            manifestPath = Files.createTempFile("lph-manifest-", ".json");
            dbPath = Files.createTempFile("lph-restore-", ".db");
            extractEntry(zipPath, MANIFEST_ENTRY, manifestPath);
            extractEntry(zipPath, DB_ENTRY, dbPath);
        } catch (IOException e) {
            throw new BackupException("解压备份失败: " + e.getMessage(), e);
        }

        try {
            // 2. 版本兼容检查：备份版本不得高于当前应用支持版本
            int backupVersion = DatabaseManager.readUserVersion(dbPath);
            if (backupVersion > DatabaseManager.CURRENT_SCHEMA_VERSION) {
                throw new BackupException("备份数据库版本(" + backupVersion + ")高于应用支持版本("
                        + DatabaseManager.CURRENT_SCHEMA_VERSION + ")，拒绝降级恢复");
            }
            // 3. 完整性校验
            DatabaseManager.validateFileIntegrity(dbPath);

            // 4. 恢复前自动创建当前数据库安全备份（失败则中止恢复）
            createBackup(false, "恢复前安全备份");

            // 5. 原子替换 + 重新初始化
            db.restoreFrom(dbPath);

            // 6. 恢复后重新检查 API Key 是否存在（SRS FR-BACKUP-009）
            log.info("数据库恢复完成，请确认 AI API Key 配置仍然有效");
        } finally {
            deleteQuietly(manifestPath);
            deleteQuietly(dbPath);
        }
    }

    /** 删除备份文件本身（绝不触碰项目源代码与外部资料）。 */
    public boolean deleteBackup(String fileName) {
        BackupInfo info = findBackup(fileName);
        try {
            return Files.deleteIfExists(info.getPath());
        } catch (IOException e) {
            throw new BackupException("删除备份失败: " + e.getMessage(), e);
        }
    }

    /** 获取备份说明（FR-BACKUP-007：明确备份范围不含外部资料）。 */
    public String backupScopeNotice() {
        return "备份仅包含应用核心管理数据（数据库）。不会备份关联目录中的项目源代码、图片、文档等外部文件，"
                + "也不会备份 AI API Key。请妥善保管备份文件。";
    }

    // ===== 内部工具 =====

    private BackupInfo findBackup(String fileName) {
        if (fileName == null || fileName.isBlank()) {
            throw new BackupException("备份文件名不能为空");
        }
        Path p = backupDir.resolve(fileName).normalize();
        if (!p.startsWith(backupDir.toAbsolutePath().normalize())
                || !Files.exists(p)) {
            throw new BackupException("备份文件不存在或路径无效: " + fileName);
        }
        return parseBackup(p);
    }

    private BackupInfo parseBackup(Path zipPath) {
        BackupInfo info = new BackupInfo();
        info.setFileName(zipPath.getFileName().toString());
        info.setPath(zipPath);
        try {
            info.setSizeBytes(Files.size(zipPath));
        } catch (IOException ignored) {
        }
        try (ZipFile zf = new ZipFile(zipPath.toFile())) {
            ZipEntry me = zf.getEntry(MANIFEST_ENTRY);
            if (me == null) {
                info.setValid(false);
                info.setNote("缺少 manifest.json");
                return info;
            }
            byte[] bytes = readAll(zf.getInputStream(me));
            JsonNode m = mapper.readTree(bytes);
            info.setCreatedAt(m.path("createdAt").asText(null));
            info.setSchemaVersion(m.path("schemaVersion").asInt(0));
            String type = m.path("backupType").asText("MANUAL");
            try { info.setBackupType(BackupInfo.BackupType.valueOf(type)); }
            catch (Exception e) { info.setBackupType(BackupInfo.BackupType.MANUAL); }
            info.setValid(verifyZipContentQuietly(zipPath));
        } catch (Exception e) {
            info.setValid(false);
            info.setNote("解析失败: " + e.getMessage());
        }
        return info;
    }

    /** 校验 ZIP 内 database.db 与 manifest.json 的 SHA-256 是否匹配 checksum.sha256。 */
    private void verifyZipContent(Path zipPath) {
        try (ZipFile zf = new ZipFile(zipPath.toFile())) {
            ZipEntry ce = zf.getEntry(CHECKSUM_ENTRY);
            ZipEntry de = zf.getEntry(DB_ENTRY);
            ZipEntry me = zf.getEntry(MANIFEST_ENTRY);
            if (ce == null || de == null || me == null) {
                throw new BackupException("备份容器不完整（缺少 database.db/manifest.json/checksum.sha256）");
            }
            String[] lines = new String(readAll(zf.getInputStream(ce)), StandardCharsets.UTF_8).split("\\r?\\n");
            String expectedDb = null, expectedManifest = null;
            for (String line : lines) {
                String[] parts = line.trim().split("\\s+");
                if (parts.length >= 2) {
                    if (DB_ENTRY.equals(parts[1])) expectedDb = parts[0];
                    if (MANIFEST_ENTRY.equals(parts[1])) expectedManifest = parts[0];
                }
            }
            if (expectedDb == null || expectedManifest == null) {
                throw new BackupException("校验文件缺少关键条目");
            }
            String actualDb = sha256(readAll(zf.getInputStream(de)));
            String actualManifest = sha256(readAll(zf.getInputStream(me)));
            if (!expectedDb.equalsIgnoreCase(actualDb)) {
                throw new BackupException("database.db 的 SHA-256 校验不匹配");
            }
            if (!expectedManifest.equalsIgnoreCase(actualManifest)) {
                throw new BackupException("manifest.json 的 SHA-256 校验不匹配");
            }
        } catch (BackupException e) {
            throw e;
        } catch (IOException e) {
            throw new BackupException("校验备份失败: " + e.getMessage(), e);
        }
    }

    private boolean verifyZipContentQuietly(Path zipPath) {
        try {
            verifyZipContent(zipPath);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** 自动备份保留策略：仅删除最旧的自动备份，保留最近 30 份；手动/安全备份不动。 */
    private void pruneAutoBackups() {
        List<BackupInfo> autos = new ArrayList<>();
        for (BackupInfo b : listBackups()) {
            if (b.getBackupType() == BackupInfo.BackupType.AUTO) {
                autos.add(b);
            }
        }
        autos.sort(Comparator.comparing(BackupInfo::getFileName, Comparator.nullsLast(Comparator.naturalOrder())));
        int excess = autos.size() - MAX_AUTO_BACKUPS;
        for (int i = 0; i < excess; i++) {
            deleteQuietly(autos.get(i).getPath());
            log.info("已清理过期自动备份: {}", autos.get(i).getFileName());
        }
    }

    private void addEntry(ZipOutputStream zos, String name, byte[] data) throws IOException {
        zos.putNextEntry(new ZipEntry(name));
        zos.write(data);
        zos.closeEntry();
    }

    private void extractEntry(Path zipPath, String entry, Path target) throws IOException {
        try (ZipFile zf = new ZipFile(zipPath.toFile())) {
            ZipEntry ze = zf.getEntry(entry);
            if (ze == null) {
                throw new IOException("备份缺少条目: " + entry);
            }
            try (InputStream in = zf.getInputStream(ze)) {
                Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
            }
        }
    }

    private byte[] readAll(InputStream in) throws IOException {
        try (InputStream i = in) {
            return i.readAllBytes();
        }
    }

    private String sha256(Path path) throws IOException {
        return sha256(Files.readAllBytes(path));
    }

    private String sha256(byte[] data) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(data);
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                sb.append(String.format("%02x", b & 0xff));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new BackupException("SHA-256 算法不可用", e);
        }
    }

    private void deleteQuietly(Path p) {
        if (p == null) return;
        try {
            Files.deleteIfExists(p);
        } catch (IOException ignored) {
        }
    }
}
