package com.localprojecthub.controller;

import com.localprojecthub.model.Project;
import com.localprojecthub.service.DevelopmentLogService;
import com.localprojecthub.service.ProjectMaterialService;
import com.localprojecthub.service.ProjectService;
import com.localprojecthub.service.TaskService;
import com.localprojecthub.service.TechnicalDecisionService;
import com.localprojecthub.service.TimelineService;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;

import java.util.function.Consumer;

/**
 * 开发记录中心（阶段四）：按项目组织开发日志、时间线、技术决策与资料管理四个页签。
 */
public class DevelopmentView {

    private final ProjectService projectService;
    private final DevelopmentLogService logService;
    private final TimelineService timelineService;
    private final TechnicalDecisionService decisionService;
    private final ProjectMaterialService materialService;
    private final Consumer<String> statusSink;
    private final BorderPane root = new BorderPane();

    private ComboBox<Project> projectCombo;
    private DevelopmentLogPanel logPanel;
    private TimelinePanel timelinePanel;
    private TechnicalDecisionPanel decisionPanel;
    private MaterialPanel materialPanel;

    public DevelopmentView(ProjectService projectService, TaskService taskService,
                           DevelopmentLogService logService, TimelineService timelineService,
                           TechnicalDecisionService decisionService, ProjectMaterialService materialService,
                           Consumer<String> statusSink) {
        this.projectService = projectService;
        this.logService = logService;
        this.timelineService = timelineService;
        this.decisionService = decisionService;
        this.materialService = materialService;
        this.statusSink = statusSink;
        buildUi(taskService);
        refreshProjects();
    }

    public BorderPane getRoot() { return root; }

    private void buildUi(TaskService taskService) {
        Label title = new Label("开发记录中心");
        title.setStyle("-fx-font-size:20px;-fx-font-weight:bold;");
        projectCombo = new ComboBox<>(FXCollections.observableArrayList());
        projectCombo.setMaxWidth(280);
        projectCombo.setOnAction(e -> onProjectChanged());
        HBox spacer = new HBox();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox top = new HBox(12, title, spacer, new Label("项目："), projectCombo);
        top.setAlignment(Pos.CENTER_LEFT);
        top.setPadding(new Insets(14, 18, 10, 18));

        logPanel = new DevelopmentLogPanel(logService, taskService, statusSink);
        timelinePanel = new TimelinePanel(timelineService, statusSink);
        decisionPanel = new TechnicalDecisionPanel(decisionService, statusSink);
        materialPanel = new MaterialPanel(materialService, statusSink);

        TabPane tabs = new TabPane();
        tabs.getTabs().addAll(
                new Tab("开发日志", logPanel.getRoot()),
                new Tab("时间线", timelinePanel.getRoot()),
                new Tab("技术决策", decisionPanel.getRoot()),
                new Tab("项目资料", materialPanel.getRoot())
        );
        root.setTop(top);
        root.setCenter(tabs);
    }

    private void refreshProjects() {
        projectCombo.setItems(FXCollections.observableArrayList(projectService.listAll()));
        if (!projectCombo.getItems().isEmpty()) {
            projectCombo.getSelectionModel().selectFirst();
            onProjectChanged();
        }
    }

    private void onProjectChanged() {
        Project p = projectCombo.getSelectionModel().getSelectedItem();
        if (p == null) return;
        long id = p.getId();
        logPanel.setProject(id);
        timelinePanel.setProject(id);
        decisionPanel.setProject(id);
        materialPanel.setProject(id);
    }
}
