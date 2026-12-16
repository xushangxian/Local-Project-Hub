package com.localprojecthub.controller;

import com.localprojecthub.dao.AppSettingDao;
import com.localprojecthub.model.Project;
import com.localprojecthub.model.ProjectType;
import com.localprojecthub.model.TechStack;
import com.localprojecthub.model.enums.ProjectStatus;
import com.localprojecthub.service.ProjectDirectoryService;
import com.localprojecthub.service.ProjectService;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputDialog;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * 项目列表面板（阶段二基础 + 阶段五增强）。
 *
 * <p>阶段五新增：卡片视图/表格视图切换（同一份数据源，选择保存到 app_settings）、
 * 关键字搜索、状态筛选、排序。</p>
 */
public class ProjectListView {

    private final ProjectService projectService;
    private final ProjectDirectoryService dirService;
    private final AppSettingDao settingDao;
    private final Consumer<ProjectDetailView> detailOpener;
    private final Consumer<String> statusSink;

    private final BorderPane root = new BorderPane();
    private TableView<Project> table;
    private FlowPane cardPane;
    private ScrollPane cardScroll;
    private StackPane centerStack;
    private TextField searchField;
    private ComboBox<String> statusFilter;
    private ComboBox<String> sortBox;
    private ToggleButton tableViewBtn;
    private ToggleButton cardViewBtn;

    private String currentView = "TABLE";

    public ProjectListView(ProjectService projectService, ProjectDirectoryService dirService,
                           AppSettingDao settingDao,
                           Consumer<ProjectDetailView> detailOpener, Consumer<String> statusSink) {
        this.projectService = projectService;
        this.dirService = dirService;
        this.settingDao = settingDao;
        this.detailOpener = detailOpener;
        this.statusSink = statusSink;
        loadSavedView();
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

    private void loadSavedView() {
        try {
            String saved = settingDao.get(AppSettingDao.KEY_DEFAULT_PROJECT_VIEW);
            if ("CARD".equalsIgnoreCase(saved)) {
                currentView = "CARD";
            }
        } catch (Exception ignored) {
            // 读取设置失败不应阻止列表使用
        }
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

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox toolbar = new HBox(8, title, spacer, newBtn, editBtn, deleteBtn, restoreBtn, refreshBtn);
        toolbar.setAlignment(Pos.CENTER_LEFT);
        toolbar.setPadding(new Insets(14, 18, 8, 18));

        // ---- 搜索 / 筛选 / 排序 / 视图切换 ----
        searchField = new TextField();
        searchField.setPromptText("搜索项目名称或描述");
        searchField.setPrefWidth(220);
        searchField.textProperty().addListener((obs, o, n) -> refresh());

        statusFilter = new ComboBox<>();
        statusFilter.getItems().add("全部状态");
        for (ProjectStatus s : ProjectStatus.values()) {
            statusFilter.getItems().add(s.getDisplayName());
        }
        statusFilter.getSelectionModel().selectFirst();
        statusFilter.setOnAction(e -> refresh());

        sortBox = new ComboBox<>();
        sortBox.getItems().addAll("按更新时间", "按名称", "按进度", "按创建时间");
        sortBox.getSelectionModel().selectFirst();
        sortBox.setOnAction(e -> refresh());

        ToggleGroup viewGroup = new ToggleGroup();
        tableViewBtn = new ToggleButton("表格视图");
        cardViewBtn = new ToggleButton("卡片视图");
        tableViewBtn.setToggleGroup(viewGroup);
        cardViewBtn.setToggleGroup(viewGroup);
        if ("CARD".equals(currentView)) {
            cardViewBtn.setSelected(true);
        } else {
            tableViewBtn.setSelected(true);
        }
        viewGroup.selectedToggleProperty().addListener((obs, oldT, newT) -> {
            if (newT == null) {
                // 不允许取消当前视图
                if ("CARD".equals(currentView)) cardViewBtn.setSelected(true);
                else tableViewBtn.setSelected(true);
                return;
            }
            currentView = (newT == cardViewBtn) ? "CARD" : "TABLE";
            try {
                settingDao.set(AppSettingDao.KEY_DEFAULT_PROJECT_VIEW, currentView);
            } catch (Exception ignored) {
            }
            applyViewVisibility();
        });

        HBox filterBar = new HBox(8, searchField, statusFilter, sortBox, tableViewBtn, cardViewBtn);
        filterBar.setAlignment(Pos.CENTER_LEFT);
        filterBar.setPadding(new Insets(0, 18, 10, 18));

        // ---- 表格视图 ----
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

        // ---- 卡片视图 ----
        cardPane = new FlowPane(12, 12);
        cardPane.setPadding(new Insets(8, 18, 18, 18));
        cardScroll = new ScrollPane(cardPane);
        cardScroll.setFitToWidth(true);
        cardScroll.setStyle("-fx-background-color:transparent;");

        centerStack = new StackPane(table, cardScroll);
        VBox.setVgrow(centerStack, Priority.ALWAYS);
        applyViewVisibility();

        VBox top = new VBox(toolbar, filterBar);
        root.setTop(top);
        root.setCenter(centerStack);
    }

    private void applyViewVisibility() {
        boolean card = "CARD".equals(currentView);
        table.setVisible(!card);
        table.setManaged(!card);
        cardScroll.setVisible(card);
        cardScroll.setManaged(card);
    }

    private TableColumn<Project, ?> col(String title, String property, int width) {
        TableColumn<Project, Object> c = new TableColumn<>(title);
        c.setCellValueFactory(new PropertyValueFactory<>(property));
        c.setPrefWidth(width);
        return c;
    }

    private ProjectStatus selectedStatus() {
        int idx = statusFilter.getSelectionModel().getSelectedIndex();
        if (idx <= 0) return null;
        return ProjectStatus.values()[idx - 1];
    }

    private String sortKey() {
        int idx = sortBox.getSelectionModel().getSelectedIndex();
        return switch (idx) {
            case 1 -> "name_asc";
            case 2 -> "progress_desc";
            case 3 -> "createdAt_desc";
            default -> "updatedAt_desc";
        };
    }

    private void refresh() {
        List<Project> projects = projectService.searchProjects(
                searchField.getText(), selectedStatus(), sortKey());
        table.setItems(FXCollections.observableArrayList(projects));
        rebuildCards(projects);
        status("已加载 " + projects.size() + " 个项目");
    }

    private void rebuildCards(List<Project> projects) {
        cardPane.getChildren().clear();
        if (projects.isEmpty()) {
            Label empty = new Label("暂无符合条件的项目");
            cardPane.getChildren().add(empty);
            return;
        }
        Map<Long, String> typeNames = new HashMap<>();
        for (ProjectType t : projectService.listProjectTypes()) {
            typeNames.put(t.getId(), t.getTypeName());
        }
        for (Project p : projects) {
            cardPane.getChildren().add(buildCard(p, typeNames));
        }
    }

    private VBox buildCard(Project p, Map<Long, String> typeNames) {
        Label name = new Label(p.getProjectName());
        name.setStyle("-fx-font-size:15px;-fx-font-weight:bold;");
        String typeName = p.getProjectTypeId() == null ? "未分类"
                : typeNames.getOrDefault(p.getProjectTypeId(), "未分类");
        Label type = new Label("性质：" + typeName);
        type.setStyle("-fx-font-size:12px;-fx-text-fill:#64748B;");

        List<TechStack> stacks = projectService.getTechStacksOf(p.getId());
        String stackText = stacks.isEmpty() ? "—"
                : stacks.stream().map(TechStack::getStackName).collect(Collectors.joining("、"));
        Label tech = new Label("技术栈：" + stackText);
        tech.setStyle("-fx-font-size:12px;-fx-text-fill:#64748B;");
        tech.setWrapText(true);

        Label state = new Label("状态：" + p.getStatus().getDisplayName()
                + "    进度：" + Math.round(p.getDisplayProgress()) + "%");
        state.setStyle("-fx-font-size:12px;-fx-text-fill:#334155;");

        Button open = new Button("查看详情");
        open.setOnAction(e -> openDetail(p.getId()));

        VBox card = new VBox(6, name, type, tech, state, open);
        card.setPadding(new Insets(12, 14, 12, 14));
        card.setPrefWidth(240);
        card.setPrefHeight(170);
        card.setStyle("-fx-background-color:white;-fx-border-color:#E2E8F0;" +
                "-fx-border-radius:8;-fx-background-radius:8;");
        return card;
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
