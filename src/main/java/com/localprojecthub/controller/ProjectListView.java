package com.localprojecthub.controller;

import com.localprojecthub.model.Project;
import com.localprojecthub.service.ProjectDirectoryService;
import com.localprojecthub.service.ProjectService;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextInputDialog;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.Optional;
import java.util.function.Consumer;

/**
 * 项目列表面板（阶段二，功能结构文档 3.2.5）。
 *
 * <p>展示项目列表，支持新建、编辑、查看详情、逻辑删除与恢复。
 * 打开详情时回调切换到 {@link ProjectDetailView}。</p>
 */
public class ProjectListView {

    private final ProjectService projectService;
    private final ProjectDirectoryService dirService;
    private final Consumer<ProjectDetailView> detailOpener;
    private final Consumer<String> statusSink;

    private final BorderPane root = new BorderPane();
    private TableView<Project> table;

    public ProjectListView(ProjectService projectService, ProjectDirectoryService dirService,
                           Consumer<ProjectDetailView> detailOpener, Consumer<String> statusSink) {
        this.projectService = projectService;
        this.dirService = dirService;
        this.detailOpener = detailOpener;
        this.statusSink = statusSink;
        buildUi();
        refresh();
    }

    public BorderPane getRoot() {
        return root;
    }

    /** 供主导航复用时刷新数据。 */
    public void refreshPublic() {
        refresh();
    }

    private void buildUi() {
        Label title = new Label("所有项目");
        title.setStyle("-fx-font-size:20px;-fx-font-weight:bold;");

        Button newBtn = new Button("+ 新建项目");
        newBtn.setStyle("-fx-background-color:#2563EB;-fx-text-fill:white;-fx-font-weight:bold;");
        newBtn.setOnAction(e -> openDetail(0));
        Button editBtn = new Button("编辑 / 详情");
        editBtn.setOnAction(e -> openSelected());
        Button deleteBtn = new Button("删除项目");
        deleteBtn.setOnAction(e -> onDelete());
        Button restoreBtn = new Button("恢复项目");
        restoreBtn.setOnAction(e -> onRestore());
        Button refreshBtn = new Button("刷新");
        refreshBtn.setOnAction(e -> refresh());

        HBox spacer = new HBox();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox toolbar = new HBox(8, title, spacer, newBtn, editBtn, deleteBtn, restoreBtn, refreshBtn);
        toolbar.setAlignment(Pos.CENTER_LEFT);
        toolbar.setPadding(new Insets(14, 18, 14, 18));

        table = new TableView<>();
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        table.setPlaceholder(new Label("暂无项目，点击新建项目开始"));
        table.getColumns().addAll(
                col("项目名称", "projectName", 160),
                col("状态", "status", 90),
                col("显示进度", "displayProgress", 90),
                col("开始日期", "startDate", 110),
                col("预计完成", "expectedEndDate", 110)
        );
        table.setRowFactory(tv -> {
            javafx.scene.control.TableRow<Project> row = new javafx.scene.control.TableRow<>();
            row.setOnMouseClicked(e -> {
                if (e.getClickCount() == 2 && !row.isEmpty()) {
                    openDetail(row.getItem().getId());
                }
            });
            return row;
        });
        VBox.setVgrow(table, Priority.ALWAYS);

        root.setTop(toolbar);
        root.setCenter(table);
    }

    private TableColumn<Project, ?> col(String title, String property, int width) {
        TableColumn<Project, Object> c = new TableColumn<>(title);
        c.setCellValueFactory(new PropertyValueFactory<>(property));
        c.setPrefWidth(width);
        return c;
    }

    private void refresh() {
        table.setItems(FXCollections.observableArrayList(projectService.listAll()));
        status("已加载 " + table.getItems().size() + " 个项目");
    }

    private void openSelected() {
        Project sel = table.getSelectionModel().getSelectedItem();
        if (sel == null) {
            showError("未选择", "请先选择一个项目");
            return;
        }
        openDetail(sel.getId());
    }

    private void openDetail(long id) {
        ProjectDetailView detail = new ProjectDetailView(projectService, dirService, id, this::refresh, statusSink);
        detailOpener.accept(detail);
    }

    private void onDelete() {
        Project sel = table.getSelectionModel().getSelectedItem();
        if (sel == null) {
            showError("未选择", "请先选择一个项目");
            return;
        }
        Optional<ButtonType> confirm = new Alert(Alert.AlertType.CONFIRMATION,
                "确定删除项目 [" + sel.getProjectName() + "]？\n这是逻辑删除，关联数据会保留但隐藏。",
                ButtonType.OK, ButtonType.CANCEL).showAndWait();
        if (confirm.isPresent() && confirm.get() == ButtonType.OK) {
            projectService.delete(sel.getId());
            status("已删除项目: " + sel.getProjectName());
            refresh();
        }
    }

    private void onRestore() {
        TextInputDialog dialog = new TextInputDialog();
        dialog.setTitle("恢复项目");
        dialog.setHeaderText("输入要恢复的项目 ID");
        dialog.setContentText("项目 ID:");
        Optional<String> result = dialog.showAndWait();
        if (result.isEmpty() || result.get().isBlank()) {
            return;
        }
        try {
            long id = Long.parseLong(result.get().trim());
            if (projectService.restore(id)) {
                status("已恢复项目: id=" + id);
                refresh();
            } else {
                showError("恢复失败", "未找到已删除的项目 id=" + id);
            }
        } catch (NumberFormatException e) {
            showError("输入错误", "项目 ID 必须是数字");
        }
    }

    private void status(String msg) {
        if (statusSink != null) {
            statusSink.accept(msg);
        }
    }

    private void showError(String title, String msg) {
        new Alert(Alert.AlertType.ERROR, msg == null ? "未知错误" : msg, ButtonType.OK).showAndWait();
    }
}
