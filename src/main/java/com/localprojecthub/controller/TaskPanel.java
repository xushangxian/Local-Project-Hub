package com.localprojecthub.controller;

import com.localprojecthub.model.Task;
import com.localprojecthub.model.enums.Priority;
import com.localprojecthub.model.enums.TaskStatus;
import com.localprojecthub.service.TaskService;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Optional;
import java.util.function.Consumer;

/** 任务管理面板（阶段三，功能结构文档任务管理）。 */
public class TaskPanel {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ISO_LOCAL_DATE;
    private final TaskService taskService;
    private final Consumer<String> statusSink;
    private final BorderPane root = new BorderPane();
    private TableView<Task> table;
    private long projectId;

    public TaskPanel(TaskService taskService, Consumer<String> statusSink) {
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
        Button newBtn = new Button("+ 新建任务");
        newBtn.setStyle("-fx-background-color:#2563EB;-fx-text-fill:white;-fx-font-weight:bold;");
        newBtn.setOnAction(e -> promptTask(null));
        Button editBtn = new Button("编辑");
        editBtn.setOnAction(e -> { Task s = sel(); if (s != null) promptTask(s); });
        Button completeBtn = new Button("完成");
        completeBtn.setOnAction(e -> act(taskService::complete, "任务已完成"));
        Button cancelBtn = new Button("取消");
        cancelBtn.setOnAction(e -> act(taskService::cancel, "任务已取消"));
        Button reopenBtn = new Button("重新开始");
        reopenBtn.setOnAction(e -> act(taskService::reopen, "任务已重新开始"));
        Button deleteBtn = new Button("删除");
        deleteBtn.setOnAction(e -> {
            Task s = sel();
            if (s == null) return;
            Optional<ButtonType> c = new Alert(Alert.AlertType.CONFIRMATION,
                    "确定删除任务 [" + s.getTitle() + "]？（逻辑删除，可恢复）",
                    ButtonType.OK, ButtonType.CANCEL).showAndWait();
            if (c.isPresent() && c.get() == ButtonType.OK) {
                taskService.delete(s.getId());
                status("任务已删除"); refresh();
            }
        });
        Button restoreBtn = new Button("恢复已删");
        restoreBtn.setOnAction(e -> restoreDeleted());
        javafx.scene.layout.FlowPane bar = new javafx.scene.layout.FlowPane(6, 6);
        bar.getChildren().addAll(newBtn, editBtn, completeBtn, cancelBtn, reopenBtn, deleteBtn, restoreBtn);

        table = new TableView<>();
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        table.setPlaceholder(new Label("该项目暂无任务"));
        table.getColumns().addAll(
                col("任务名称", "title", 180),
                col("状态", "status", 90),
                col("优先级", "priority", 80),
                col("截止日期", "dueDate", 110),
                col("完成时间", "completedAt", 150)
        );
        root.setTop(bar);
        root.setCenter(table);
    }

    private TableColumn<Task, ?> col(String title, String prop, int w) {
        TableColumn<Task, Object> c = new TableColumn<>(title);
        c.setCellValueFactory(new PropertyValueFactory<>(prop));
        c.setPrefWidth(w);
        return c;
    }

    private Task sel() {
        Task s = table.getSelectionModel().getSelectedItem();
        if (s == null) showError("请先选择一个任务");
        return s;
    }

    private void act(java.util.function.LongConsumer action, String msg) {
        Task s = sel();
        if (s == null) return;
        try {
            action.accept(s.getId());
            status(msg); refresh();
        } catch (Exception ex) {
            showError(ex.getMessage());
        }
    }

    private void refresh() {
        if (projectId > 0) {
            table.setItems(FXCollections.observableArrayList(taskService.listByProject(projectId)));
        }
    }

    private void promptTask(Task existing) {
        if (projectId <= 0) { showError("请先选择一个项目"); return; }
        Dialog<Task> dialog = new Dialog<>();
        dialog.setTitle(existing == null ? "新建任务" : "编辑任务");
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        TextField title = new TextField(existing == null ? "" : existing.getTitle());
        TextArea desc = new TextArea(existing == null ? "" : (existing.getDescription() == null ? "" : existing.getDescription()));
        desc.setPrefRowCount(3);
        ComboBox<TaskStatus> statusBox = new ComboBox<>(FXCollections.observableArrayList(TaskStatus.values()));
        statusBox.setValue(existing == null ? TaskStatus.TODO : existing.getStatus());
        ComboBox<Priority> prioBox = new ComboBox<>(FXCollections.observableArrayList(Priority.values()));
        prioBox.setValue(existing == null ? Priority.MEDIUM : existing.getPriority());
        DatePicker due = new DatePicker(toDate(existing == null ? null : existing.getDueDate()));
        GridPane grid = new GridPane();
        grid.setHgap(10); grid.setVgap(8); grid.setPadding(new Insets(12));
        grid.add(new Label("任务名称"), 0, 0); grid.add(title, 1, 0);
        grid.add(new Label("说明"), 0, 1); grid.add(desc, 1, 1);
        grid.add(new Label("状态"), 0, 2); grid.add(statusBox, 1, 2);
        grid.add(new Label("优先级"), 0, 3); grid.add(prioBox, 1, 3);
        grid.add(new Label("截止日期"), 0, 4); grid.add(due, 1, 4);
        dialog.getDialogPane().setContent(grid);
        dialog.setResultConverter(bt -> {
            if (bt == ButtonType.OK) {
                Task t = existing == null ? new Task() : existing;
                t.setProjectId(projectId);
                t.setTitle(title.getText().trim());
                t.setDescription(desc.getText());
                t.setStatus(statusBox.getValue());
                t.setPriority(prioBox.getValue());
                t.setDueDate(due.getValue() == null ? null : due.getValue().format(DATE_FMT));
                return t;
            }
            return null;
        });
        Task result = dialog.showAndWait().orElse(null);
        if (result == null) return;
        try {
            if (existing == null) { taskService.create(result); status("任务已创建"); }
            else { taskService.update(result); status("任务已更新"); }
            refresh();
        } catch (Exception ex) {
            showError(ex.getMessage());
        }
    }

    private void restoreDeleted() {
        TextInputDialogWrap dialog = new TextInputDialogWrap("恢复任务", "输入已删除任务 ID");
        String id = dialog.show();
        if (id == null || id.isBlank()) return;
        try {
            if (taskService.restore(Long.parseLong(id.trim()))) { status("任务已恢复"); refresh(); }
            else showError("未找到已删除任务 id=" + id);
        } catch (NumberFormatException e) { showError("ID 必须是数字"); }
    }

    private LocalDate toDate(String iso) {
        if (iso == null || iso.isBlank()) return null;
        try { return LocalDate.parse(iso.substring(0, 10), DATE_FMT); } catch (Exception e) { return null; }
    }

    private void status(String m) { if (statusSink != null) statusSink.accept(m); }
    private void showError(String m) { new Alert(Alert.AlertType.ERROR, m == null ? "未知错误" : m, ButtonType.OK).showAndWait(); }

    /** 轻量文本输入弹窗（避免重复代码）。 */
    private static class TextInputDialogWrap {
        private final String title; private final String header;
        TextInputDialogWrap(String title, String header) { this.title = title; this.header = header; }
        String show() {
            javafx.scene.control.TextInputDialog d = new javafx.scene.control.TextInputDialog();
            d.setTitle(title); d.setHeaderText(header); d.setContentText("任务 ID:");
            return d.showAndWait().orElse(null);
        }
    }
}
