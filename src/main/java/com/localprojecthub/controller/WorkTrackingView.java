package com.localprojecthub.controller;

import com.localprojecthub.model.Project;
import com.localprojecthub.model.enums.ProgressMode;
import com.localprojecthub.service.MilestoneService;
import com.localprojecthub.service.ProgressService;
import com.localprojecthub.service.ProjectService;
import com.localprojecthub.service.TaskService;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.function.Consumer;

/**
 * 任务与里程碑工作区（阶段三）：按项目查看任务、里程碑与进度。
 *
 * <p>顶部选择项目并展示进度；TabPane 承载任务面板与里程碑面板。
 * 两个面板复用 Service 层，不重复实现业务规则。</p>
 */
public class WorkTrackingView {

    private final ProjectService projectService;
    private final TaskService taskService;
    private final MilestoneService milestoneService;
    private final ProgressService progressService;
    private final Consumer<String> statusSink;
    private final BorderPane root = new BorderPane();

    private ComboBox<Project> projectCombo;
    private Label progressLabel;
    private javafx.scene.control.ProgressBar progressBar;
    private TaskPanel taskPanel;
    private MilestonePanel milestonePanel;

    public WorkTrackingView(ProjectService projectService, TaskService taskService,
                            MilestoneService milestoneService, ProgressService progressService,
                            Consumer<String> statusSink) {
        this.projectService = projectService;
        this.taskService = taskService;
        this.milestoneService = milestoneService;
        this.progressService = progressService;
        this.statusSink = statusSink;
        buildUi();
        refreshProjects();
    }

    public BorderPane getRoot() { return root; }

    private void buildUi() {
        Label title = new Label("任务中心");
        title.setStyle("-fx-font-size:20px;-fx-font-weight:bold;");
        projectCombo = new ComboBox<>(FXCollections.observableArrayList());
        projectCombo.setMaxWidth(280);
        projectCombo.setOnAction(e -> onProjectChanged());
        progressLabel = new Label("进度：—");
        HBox spacer = new HBox();
        HBox.setHgrow(spacer, javafx.scene.layout.Priority.ALWAYS);
        HBox top = new HBox(12, title, spacer, new Label("项目："), projectCombo, progressLabel);
        top.setAlignment(Pos.CENTER_LEFT);
        top.setPadding(new Insets(14, 18, 10, 18));

        taskPanel = new TaskPanel(taskService, statusSink);
        milestonePanel = new MilestonePanel(milestoneService, taskService, statusSink);
        javafx.scene.control.TabPane tabs = new javafx.scene.control.TabPane();
        tabs.getTabs().addAll(
                new javafx.scene.control.Tab("任务", taskPanel.getRoot()),
                new javafx.scene.control.Tab("里程碑", milestonePanel.getRoot())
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
        taskPanel.setProject(id);
        milestonePanel.setProject(id);
        updateProgress(id);
    }

    private void updateProgress(long projectId) {
        Project p = projectService.getById(projectId);
        int percent = progressService.displayPercent(p.getDisplayProgress());
        progressLabel.setText("进度：" + percent + "%（" +
                (p.getProgressMode() == com.localprojecthub.model.enums.ProgressMode.AUTO ? "自动" : "手动") + "）");
    }
}
