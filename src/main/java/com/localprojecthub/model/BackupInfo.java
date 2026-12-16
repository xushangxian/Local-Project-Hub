package com.localprojecthub.model;

import java.nio.file.Path;

/**
 * 备份记录信息值对象（阶段七，FR-BACKUP-003）。
 *
 * <p>从备份 ZIP 的 manifest.json 解析，并附带文件系统信息。仅展示核心管理数据备份，
 * 不包含项目源代码与外部资料。</p>
 */
public class BackupInfo {

    public enum BackupType {
        MANUAL("手动备份"), AUTO("自动备份"), SAFETY("恢复前安全备份");
        private final String displayName;
        BackupType(String displayName) { this.displayName = displayName; }
        public String getDisplayName() { return displayName; }
    }

    private String fileName;
    private Path path;
    private BackupType backupType;
    private String createdAt;      // ISO 8601
    private int schemaVersion;
    private long sizeBytes;
    private boolean valid;         // SHA-256 与 manifest 校验通过
    private String note;

    public String getFileName() { return fileName; }
    public void setFileName(String fileName) { this.fileName = fileName; }
    public Path getPath() { return path; }
    public void setPath(Path path) { this.path = path; }
    public BackupType getBackupType() { return backupType; }
    public void setBackupType(BackupType backupType) { this.backupType = backupType; }
    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }
    public int getSchemaVersion() { return schemaVersion; }
    public void setSchemaVersion(int schemaVersion) { this.schemaVersion = schemaVersion; }
    public long getSizeBytes() { return sizeBytes; }
    public void setSizeBytes(long sizeBytes) { this.sizeBytes = sizeBytes; }
    public boolean isValid() { return valid; }
    public void setValid(boolean valid) { this.valid = valid; }
    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }
}
