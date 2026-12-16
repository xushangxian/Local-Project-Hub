package com.localprojecthub.controller;

import com.localprojecthub.model.DevelopmentLog;
import com.localprojecthub.model.Project;
import com.localprojecthub.model.ProjectMaterial;
import com.localprojecthub.model.Task;
import com.localprojecthub.service.DashboardService;
import com.localprojecthub.service.ProjectService;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * 首页仪表盘（SRS FR-DASH-001~006，开发实施计划阶段 5）。
 *
 * <p>展示项目统计、近期项目、各项目进度、待完成任务与近期截止、最近开发记录、
 * 最近添加的资料与 AI 建议待处理入口。只读展示，数据每次显示时刷新。</p>
 */
public class DashboardView {

    private final DashboardService dashboardService;
    private final ProjectService projectService;
    private final Consumer<String> statusSink;
    private final BorderPane root = new BorderPane();

    private Label totalValue;
    private Label inProgressValue;
    private Label completedValue;
    private Label pausedValue;
    private Label aiValue;
    private TableView<Project> recentProjectsTable;
    private TableView<Project> progressTable;
    private TableView<Task> pendingTasksTable;
    private TableView<DevelopmentLog> recentLogsTable;
    private TableView<ProjectMaterial> recentMaterialsTable;

    public DashboardView(DashboardService dashboardService, ProjectService projectService,
                         Consumer<String> statusSink) {
        this.dashboardService = dashboardService;
        this.projectService = projectService;
        this.statusSink = statusSink;
        buildUi();
    }

    public BorderPane getRoot() { return root; }

    private void buildUi() {
        Label title = new Label("首页");
        title.setStyle("-fx-font-size:20px;-fx-font-weight:bold;");
        Button refreshBtn = new Button("刷新");
        refreshBtn.setOnAction(e -> {
            refresh();
            if (statusSink != null) statusSink.accept("首页已刷新");
        });
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox top = new HBox(8, title, spacer, refreshBtn);
        top.setAlignment(Pos.CENTER_LEFT);
        top.setPadding(new Insets(14, 18, 10, 18));

        // ---- 统计卡片 ----
        totalValue = bigValue();
        inProgressValue = bigValue();
        completedValue = bigValue();
        pausedValue = bigValue();
        aiValue = bigValue();
        FlowPane cards = new FlowPane(12, 12,
                statCard("项目总数", totalValue, "#2563EB"),
                statCard("进行中", inProgressValue, "#16A34A"),
                statCard("已完成", completedValue, "#7C3AED"),
                statCard("已暂停", pausedValue, "#D97706"),
                statCard("待处理 AI 建议", aiValue, "#DC2626"));
        cards.setPadding(new Insets(0, 18, 10, 18));

        // ---- 近期项目 ----
        recentProjectsTable = new TableView<>();
        recentProjectsTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        recentProjectsTable.setPlaceholder(new Label("暂无项目"));
        recentProjectsTable.getColumns().addAll(
                col("项目名称", 160, p -> p.getProjectName()),
                col("状态", 90, p -> p.getStatus() == null ? "" : p.getStatus().getDisplayName()),
                col("进度", 80, p -> Math.round(p.getDisplayProgress()) + "%"),
                col("更新时间", 150, p -> p.getUpdatedAt())
        );
        recentProjectsTable.setPrefHeight(180);

        // ---- 各项目进度 ----
        progressTable = new TableView<>();
        progressTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        progressTable.setPlaceholder(new Label("暂无项目"));
        progressTable.getColumns().addAll(
                col("项目名称", 180, p -> p.getProjectName()),
                col("状态", 100, p -> p.getStatus() == null ? "" : p.getStatus().getDisplayName()),
                col("完成进度", 120, p -> Math.round(p.getDisplayProgress()) + "%")
        );
        progressTable.setPrefHeight(180);

        // ---- 待完成任务与近期截止 ----
        pendingTasksTable = new TableView<>();
        pendingTasksTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        pendingTasksTable.setPlaceholder(new Label("暂无待完成任务"));
        Map<Long, String> projectNames = new HashMap<>();
        pendingTasksTable.getColumns().addAll(
                col("任务", 180, t -> t.getTitle()),
                col("所属项目", 140, t -> projectNames.getOrDefault(t.getProjectId(), "")),
                col("状态", 90, t -> t.getStatus() == null ? "" : t.getStatus().name()),
                col("截止日期", 110, t -> t.getDueDate() == null ? "—" : t.getDueDate())
        );
        pendingTasksTable.setPrefHeight(180);

        // ---- 最近开发记录 ----
        recentLogsTable = new TableView<>();
        recentLogsTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        recentLogsTable.setPlaceholder(new Label("暂无开发记录"));
        recentLogsTable.getColumns().addAll(
                col("标题", 180, l -> l.getTitle()),
                col("所属项目", 140, l -> projectNames.getOrDefault(l.getProjectId(), "")),
                col("类型", 90, l -> l.getLogType() == null ? "" : l.getLogType().getDisplayName()),
                col("记录时间", 150, l -> l.getRecordedAt())
        );
        recentLogsTable.setPrefHeight(180);

        // ---- 最近添加的资料 ----
        recentMaterialsTable = new TableView<>();
        recentMaterialsTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        recentMaterialsTable.setPlaceholder(new Label("暂无资料"));
        recentMaterialsTable.getColumns().addAll(
                col("资料名称", 180, m -> m.getMaterialName()),
                col("所属项目", 140, m -> projectNames.getOrDefault(m.getProjectId(), "")),
                col("类型", 90, m -> m.getMaterialType() == null ? "" : m.getMaterialType().getDisplayName()),
                col("添加时间", 150, m -> m.getCreatedAt())
        );
        recentMaterialsTable.setPrefHeight(180);

        VBox content = new VBox(10);
        content.setPadding(new Insets(0, 0, 18, 0));
        content.getChildren().addAll(
                cards,
                section("近期项目", recentProjectsTable),
                section("各项目完成进度", progressTable),
                section("待完成任务与近期截止", pendingTasksTable),
                section("最近开发记录", recentLogsTable),
                section("最近添加的资料", recentMaterialsTable)
        );
        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background-color:transparent;");

        // 用 projectNames 供单元格提取器引用（lambda 捕获同一 map）
        this.projectNameCache = projectNames;

        root.setTop(top);
        root.setCenter(scroll);
    }

    private Map<Long, String> projectNameCache;

    private VBox section(String titleText, Node table) {
        Label label = new Label(titleText);
        label.setStyle("-fx-font-size:14px;-fx-font-weight:bold;-fx-padding:0 0 4 0;");
        VBox box = new VBox(4, label, table);
        box.setPadding(new Insets(0, 18, 0, 18));
        return box;
    }

    private VBox statCard(String label, Label valueLabel, String color) {
        Label caption = new Label(label);
        caption.setStyle("-fx-font-size:12px;-fx-text-fill:#64748B;");
        valueLabel.setStyle("-fx-font-size:26px;-fx-font-weight:bold;-fx-text-fill:" + color + ";");
        VBox card = new VBox(4, caption, valueLabel);
        card.setPadding(new Insets(12, 18, 12, 18));
        card.setPrefWidth(150);
        card.setStyle("-fx-background-color:white;-fx-border-color:#E2E8F0;-fx-border-radius:8;" +
                "-fx-background-radius:8;");
        return card;
    }

    private Label bigValue() {
        Label l = new Label("0");
        return l;
    }

    private <T> TableColumn<T, String> col(String title, int width, Function<T, String> extractor) {
        TableColumn<T, String> c = new TableColumn<>(title);
        c.setCellValueFactory(cd -> new SimpleStringProperty(extractor.apply(cd.getValue())));
        c.setPrefWidth(width);
        return c;
    }

    /** 重新加载首页全部数据（首页数据变化后调用）。 */
    public void refresh() {
        try {
            DashboardService.DashboardStats stats = dashboardService.getStats();
            totalValue.setText(String.valueOf(stats.totalProjects));
            inProgressValue.setText(String.valueOf(stats.inProgressProjects));
            completedValue.setText(String.valueOf(stats.completedProjects));
            pausedValue.setText(String.valueOf(stats.pausedProjects));
            aiValue.setText(String.valueOf(stats.pendingAiSuggestions));

            // 项目名缓存，供任务/日志/资料表显示所属项目
            projectNameCache.clear();
            for (Project p : projectService.listAll()) {
                projectNameCache.put(p.getId(), p.getProjectName());
            }

            List<Project> recent = dashboardService.listRecentProjects(8);
            recentProjectsTable.setItems(FXCollections.observableArrayList(recent));
            progressTable.setItems(FXCollections.observableArrayList(dashboardService.listProjectProgress()));
            pendingTasksTable.setItems(FXCollections.observableArrayList(dashboardService.listPendingTasks(10)));
            recentLogsTable.setItems(FXCollections.observableArrayList(dashboardService.listRecentLogs(10)));
            recentMaterialsTable.setItems(FXCollections.observableArrayList(dashboardService.listRecentMaterials(10)));
        } catch (Exception e) {
            if (statusSink != null) {
                statusSink.accept("首页数据加载失败：" + e.getMessage());
            }
        }
    }
}
