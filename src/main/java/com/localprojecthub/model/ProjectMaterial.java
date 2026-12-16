package com.localprojecthub.model;

import com.localprojecthub.model.enums.AvailabilityStatus;
import com.localprojecthub.model.enums.MaterialType;

/**
 * 项目资料实体，映射 project_materials 表（数据库设计文档 4.13）。
 *
 * <p>只记录外部文件路径，不复制原始文件；路径失效只更新 availability_status，
 * 不删除资料记录；删除资料记录不会删除原始文件（FR-FILE-003/004）。</p>
 */
public class ProjectMaterial extends BaseEntity {

    private long projectId;
    private String materialName;
    private String materialPath;
    private MaterialType materialType = MaterialType.OTHER;
    private String description;
    private AvailabilityStatus availabilityStatus = AvailabilityStatus.UNKNOWN;
    private String createdAt;
    private String updatedAt;

    public long getProjectId() { return projectId; }
    public void setProjectId(long projectId) { this.projectId = projectId; }
    public String getMaterialName() { return materialName; }
    public void setMaterialName(String materialName) { this.materialName = materialName; }
    public String getMaterialPath() { return materialPath; }
    public void setMaterialPath(String materialPath) { this.materialPath = materialPath; }
    public MaterialType getMaterialType() { return materialType; }
    public void setMaterialType(MaterialType materialType) { this.materialType = materialType; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public AvailabilityStatus getAvailabilityStatus() { return availabilityStatus; }
    public void setAvailabilityStatus(AvailabilityStatus availabilityStatus) { this.availabilityStatus = availabilityStatus; }
    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }
    public String getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(String updatedAt) { this.updatedAt = updatedAt; }
}
