package com.localprojecthub.model;

import java.util.ArrayList;
import java.util.List;

/** 项目详情聚合视图：项目主体 + 技术栈 + 目录（阶段二项目详情展示）。 */
public class ProjectDetail {

    private final Project project;
    private final List<TechStack> techStacks = new ArrayList<>();
    private final List<ProjectDirectory> directories = new ArrayList<>();

    public ProjectDetail(Project project) {
        this.project = project;
    }

    public Project getProject() {
        return project;
    }

    public List<TechStack> getTechStacks() {
        return techStacks;
    }

    public List<ProjectDirectory> getDirectories() {
        return directories;
    }
}
