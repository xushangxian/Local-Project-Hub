package com.localprojecthub.controller;

import com.localprojecthub.database.DatabaseManager;
import com.localprojecthub.service.MilestoneService;
import com.localprojecthub.service.ProgressService;
import com.localprojecthub.service.ProjectDirectoryService;
import com.localprojecthub.service.TaskService;
import com.localprojecthub.service.ProjectService;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 主窗口控制器：负责导航与内容区视图切换。
 *
 * <p>阶段二接入：持有 Service 实例，点击「所有项目」切换到
 * {@link ProjectListView}，项目详情由列表回调切换到 {@link ProjectDetailView}。
 * 其余导航项在此基线中禁用，留待后续阶段实现。</p>
 */
public class MainController {

    private static final Logger log = LoggerFactory.getLogger(MainController.class);

    @FXML
    private Label statusLabel;
    @FXML
    private StackPane contentStack;
    @FXML
    private VBox homePane;

    private ProjectService projectService;
    private ProjectDirectoryService dirService;
    private TaskService taskService;
    private MilestoneService milestoneService;
    private ProgressService progressService;
    private WorkTrackingView workTracking;
    private Node homeView;
    private ProjectListView projectList;

    @FXML
    public void initialize() {
        DatabaseManager db = DatabaseManager.getInstance();
        this.projectService = new ProjectService(db);
        this.dirService = new ProjectDirectoryService(db);
        this.taskService = new TaskService(db);
        this.milestoneService = new MilestoneService(db);
        this.progressService = new ProgressService(db);
        this.homeView = homePane;
        setStatus("就绪 · 项目档案管理已就绪");
        log.debug("主窗口控制器初始化完成（阶段二）");
    }

    @FXML
    private void onHome() {
        show(homeView);
        setStatus("首页");
    }

    @FXML
    private void onProjects() {
        if (projectList == null) {
            projectList = new ProjectListView(projectService, dirService, this::showDetail, this::setStatus);
        } else {
            projectList.refreshPublic();
        }
        show(projectList.getRoot());
    }

    @FXML
    private void onTasks() {
        if (workTracking == null) {
            workTracking = new WorkTrackingView(projectService, taskService, milestoneService, progressService, this::setStatus);
        }
        show(workTracking.getRoot());
        setStatus("任务中心");
    }

    private void showDetail(ProjectDetailView detail) {
        show(detail.getRoot());
    }

    private void show(Node node) {
        if (contentStack == null || node == null) {
            return;
        }
        if (!contentStack.getChildren().contains(node)) {
            contentStack.getChildren().add(node);
        }
        for (Node child : contentStack.getChildren()) {
            child.setVisible(child == node);
            child.setManaged(child == node);
        }
    }

    private void setStatus(String msg) {
        if (statusLabel != null) {
            statusLabel.setText(msg);
        }
    }
}
