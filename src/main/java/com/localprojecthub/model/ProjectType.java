package com.localprojecthub.model;

/** 项目性质实体，映射 project_types 表（数据库设计文档 4.1）。 */
public class ProjectType extends BaseEntity {

    private String typeName;
    private String description;
    private String createdAt;

    public String getTypeName() {
        return typeName;
    }

    public void setTypeName(String typeName) {
        this.typeName = typeName;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(String createdAt) {
        this.createdAt = createdAt;
    }
}
