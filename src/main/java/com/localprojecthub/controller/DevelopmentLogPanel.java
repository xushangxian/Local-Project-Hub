package com.localprojecthub.controller;

import com.localprojecthub.model.DevelopmentLog;
import com.localprojecthub.model.DevelopmentLogVersion;
import com.localprojecthub.model.Task;
import com.localprojecthub.model.enums.LogType;
import com.localprojecthub.model.enums.SourceType;
import com.localprojecthub.service.DevelopmentLogService;
import com.localprojecthub.service.TaskService;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.util.Callback;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * 开发日志面板（阶段四）：手动日志 CRUD、任务关联、历史版本查看、逻辑删除恢复。
 */
public class DevelopmentLogPanel {

    private final DevelopmentLogService logService;
    private final TaskService taskService;
    private final Consumer<String> statusSink;
    private final BorderPane root = new BorderPane();

    private TableView<DevelopmentLog> table;
    private long projectId;

    public DevelopmentLogPanel(DevelopmentLogService logService, TaskService taskService,
                               Consumer<String> statusSink) {
        this.logService = logService;
        this.taskService = taskService;
        this.statusSink = statusSink;
        buildUi();
    }

    public BorderPane getRoot() { return root; }

    public void setProject(long projectId) {
        this.projectId = projectId;
        refresh();
    }

    private void buildUi() {
        Button addBtn = new Button("新建日志");
        addBtn.setOnAction(e -> promptLog(null));
        Button editBtn = new Button("编辑");
        editBtn.setOnAction(e -> { DevelopmentLog l = sel(); if (l != null) promptLog(l); });
        Button historyBtn = new Button("历史版本");
        historyBtn.setOnAction(e -> showHistory());
        Button deleteBtn = new Button("删除");
        deleteBtn.setOnAction(e -> {
            DevelopmentLog l = sel();
            if (l == null) return;
            Optional<ButtonType> c = new Alert(Alert.AlertType.CONFIRMATION,
                    "确定删除日志 [" + l.getTitle() + "]？（逻辑删除，可恢复）",
                    ButtonType.OK, ButtonType.CANCEL).showAndWait();
            if (c.isPresent() && c.get() == ButtonType.OK) {
                try { logService.delete(l.getId()); status("日志已删除"); refresh(); }
                catch (Exception ex) { showError(ex.getMessage()); }
            }
        });
        Button restoreBtn = new Button("恢复已删");
        restoreBtn.setOnAction(e -> restoreDeleted());
        FlowPane bar = new FlowPane(6, 6, addBtn, editBtn, historyBtn, deleteBtn, restoreBtn);
        bar.setPadding(new Insets(8));

        table = new TableView<>();
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        table.setPlaceholder(new Label("该项目暂无开发日志"));
        table.getColumns().addAll(
                col("标题", "title", 160),
                col("类型", "logType", 90),
                col("来源", "sourceType", 90),
                col("记录时间", "recordedAt", 140)
        );
        root.setTop(bar);
        root.setCenter(table);
    }

    @SuppressWarnings("unchecked")
    private TableColumn<DevelopmentLog, ?> col(String title, String prop, int w) {
        TableColumn<DevelopmentLog, Object> c = new TableColumn<>(title);
        c.setCellValueFactory(new PropertyValueFactory<>(prop));
        c.setPrefWidth(w);
        return c;
    }

    private DevelopmentLog sel() {
        DevelopmentLog l = table.getSelectionModel().getSelectedItem();
        if (l == null) showError("请先选择一条日志");
        return l;
    }

    private void refresh() {
        if (projectId > 0) {
            table.setItems(FXCollections.observableArrayList(logService.listByProject(projectId)));
        }
    }

    private void promptLog(DevelopmentLog existing) {
        if (projectId <= 0) { showError("请先选择一个项目"); return; }
        Dialog<DevelopmentLog> dialog = new Dialog<>();
        dialog.setTitle(existing == null ? "新建开发日志" : "编辑开发日志");
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

        TextField title = new TextField(existing == null ? "" : existing.getTitle());
        TextArea content = new TextArea(existing == null ? "" : nullToEmpty(existing.getContent()));
        content.setPrefRowCount(6);
        ComboBox<LogType> typeBox = new ComboBox<>(FXCollections.observableArrayList(LogType.values()));
        typeBox.setValue(existing == null ? LogType.DAILY : existing.getLogType());
        ComboBox<SourceType> sourceBox = new ComboBox<>(FXCollections.observableArrayList(SourceType.values()));
        sourceBox.setValue(existing == null ? SourceType.MANUAL : existing.getSourceType());

        // 任务多选（只允许同项目任务）
        ListView<Task> taskList = new ListView<>();
        List<Task> tasks = taskService.listByProject(projectId);
        taskList.setItems(FXCollections.observableArrayList(tasks));
        taskList.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        taskList.setCellFactory(new Callback<ListView<Task>, ListCell<Task>>() {
            @Override
            public ListCell<Task> call(ListView<Task> lv) {
                return new ListCell<Task>() {
                    @Override
                    protected void updateItem(Task t, boolean empty) {
                        super.updateItem(t, empty);
                        setText(empty || t == null ? null : t.getTitle());
                    }
                };
            }
        });
        if (existing != null) {
            List<Long> linked = logService.taskIdsOf(existing.getId());
            for (int i = 0; i < tasks.size(); i++) {
                if (linked.contains(tasks.get(i).getId())) {
                    taskList.getSelectionModel().select(i);
                }
            }
        }

        GridPane grid = new GridPane();
        grid.setHgap(10); grid.setVgap(8); grid.setPadding(new Insets(12));
        grid.add(new Label("标题"), 0, 0); grid.add(title, 1, 0);
        grid.add(new Label("类型"), 0, 1); grid.add(typeBox, 1, 1);
        grid.add(new Label("来源"), 0, 2); grid.add(sourceBox, 1, 2);
        grid.add(new Label("内容"), 0, 3); grid.add(content, 1, 3);
        grid.add(new Label("关联任务（可多选）"), 0, 4); grid.add(taskList, 1, 4);
        dialog.getDialogPane().setContent(grid);

        dialog.setResultConverter(bt -> {
            if (bt == ButtonType.OK) {
                DevelopmentLog l = existing == null ? new DevelopmentLog() : existing;
                l.setProjectId(projectId);
                l.setTitle(title.getText().trim());
                l.setContent(content.getText());
                l.setLogType(typeBox.getValue());
                l.setSourceType(sourceBox.getValue());
                List<Long> ids = taskList.getSelectionModel().getSelectedItems().stream()
                        .map(Task::getId).collect(Collectors.toList());
                l.setPendingTaskIds(new ArrayList<>(ids));
                return l;
            }
            return null;
        });

        DevelopmentLog result = dialog.showAndWait().orElse(null);
        if (result == null) return;
        try {
            if (existing == null) { logService.create(result); status("日志已创建"); }
            else { logService.update(result); status("日志已更新（旧版本已存档）"); }
            refresh();
        } catch (Exception ex) {
            showError(ex.getMessage());
        }
    }

    private void showHistory() {
        DevelopmentLog l = sel();
        if (l == null) return;
        List<DevelopmentLogVersion> versions = logService.versionsOf(l.getId());
        StringBuilder sb = new StringBuilder();
        if (versions.isEmpty()) {
            sb.append("该日志尚无历史版本（仅在正式修改旧内容时存档）。");
        } else {
            for (DevelopmentLogVersion v : versions) {
                sb.append("=== 版本 ").append(v.getVersionNo()).append(" · ")
                        .append(v.getCreatedAt()).append(" ===\n")
                        .append(v.getTitle()).append("\n")
                        .append(nullToEmpty(v.getContent())).append("\n\n");
            }
        }
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle("历史版本");
        alert.setHeaderText("日志 [" + l.getTitle() + "] 的历史版本");
        TextArea ta = new TextArea(sb.toString());
        ta.setEditable(false);
        ta.setPrefRowCount(18);
        ta.setPrefColumnCount(60);
        alert.getDialogPane().setContent(ta);
        alert.showAndWait();
    }

    private void restoreDeleted() {
        javafx.scene.control.TextInputDialog d = new javafx.scene.control.TextInputDialog();
        d.setTitle("恢复日志");
        d.setHeaderText("输入已删除日志 ID");
        d.setContentText("日志 ID:");
        String id = d.showAndWait().orElse(null);
        if (id == null || id.isBlank()) return;
        try {
            if (logService.restore(Long.parseLong(id.trim()))) { status("日志已恢复"); refresh(); }
            else showError("未找到已删除日志 id=" + id);
        } catch (NumberFormatException e) {
            showError("ID 必须是数字");
        }
    }

    private String nullToEmpty(String s) { return s == null ? "" : s; }
    private void status(String m) { if (statusSink != null) statusSink.accept(m); }
    private void showError(String m) {
        new Alert(Alert.AlertType.ERROR, m == null ? "未知错误" : m, ButtonType.OK).showAndWait();
    }
}
