package com.localprojecthub.model;

/** 技术栈实体，映射 tech_stacks 表（数据库设计文档 4.2）。 */
public class TechStack extends BaseEntity {

    private String stackName;
    private String category;
    private String description;
    private String createdAt;

    public String getStackName() {
        return stackName;
    }

    public void setStackName(String stackName) {
        this.stackName = stackName;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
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
