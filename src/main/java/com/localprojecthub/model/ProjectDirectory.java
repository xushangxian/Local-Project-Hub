package com.localprojecthub.model;

import com.localprojecthub.model.enums.AvailabilityStatus;
import com.localprojecthub.model.enums.UsageType;

/**
 * 项目目录实体，映射 project_directories 表（数据库设计文档 4.5）。
 *
 * <p>一个项目可关联多个目录，但最多一个主目录（is_main=1）。
 * 数据库只保存路径引用，不保存文件本身、不复制/移动/删除用户原始文件。</p>
 */
public class ProjectDirectory extends BaseEntity {

    private long projectId;
    private String directoryName;
    private String directoryPath;
    private UsageType usageType = UsageType.OTHER;
    private boolean main = false;
    private AvailabilityStatus availabilityStatus = AvailabilityStatus.UNKNOWN;
    private String createdAt;
    private String updatedAt;

    public long getProjectId() {
        return projectId;
    }

    public void setProjectId(long projectId) {
        this.projectId = projectId;
    }

    public String getDirectoryName() {
        return directoryName;
    }

    public void setDirectoryName(String directoryName) {
        this.directoryName = directoryName;
    }

    public String getDirectoryPath() {
        return directoryPath;
    }

    public void setDirectoryPath(String directoryPath) {
        this.directoryPath = directoryPath;
    }

    public UsageType getUsageType() {
        return usageType;
    }

    public void setUsageType(UsageType usageType) {
        this.usageType = usageType;
    }

    public boolean isMain() {
        return main;
    }

    public void setMain(boolean main) {
        this.main = main;
    }

    public AvailabilityStatus getAvailabilityStatus() {
        return availabilityStatus;
    }

    public void setAvailabilityStatus(AvailabilityStatus availabilityStatus) {
        this.availabilityStatus = availabilityStatus;
    }

    public String getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(String createdAt) {
        this.createdAt = createdAt;
    }

    public String getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(String updatedAt) {
        this.updatedAt = updatedAt;
    }
}
