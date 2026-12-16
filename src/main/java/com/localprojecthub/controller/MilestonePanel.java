package com.localprojecthub.controller;

import com.localprojecthub.model.Milestone;
import com.localprojecthub.model.Task;
import com.localprojecthub.model.enums.MilestoneStatus;
import com.localprojecthub.service.MilestoneService;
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
import javafx.scene.control.cell.CheckBoxListCell;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.control.ListView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/** 里程碑管理面板（阶段三）：CRUD、手动确认完成、任务多对多关联。 */
public class MilestonePanel {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ISO_LOCAL_DATE;
    private final MilestoneService milestoneService;
    private final TaskService taskService;
    private final Consumer<String> statusSink;
    private final BorderPane root = new BorderPane();
    private TableView<Milestone> table;
    private Label hintLabel;
    private long projectId;

    public MilestonePanel(MilestoneService milestoneService, TaskService taskService, Consumer<String> statusSink) {
        this.milestoneService = milestoneService;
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
        Button newBtn = new Button("+ 新建里程碑");
        newBtn.setStyle("-fx-background-color:#2563EB;-fx-text-fill:white;-fx-font-weight:bold;");
        newBtn.setOnAction(e -> promptMilestone(null));
        Button editBtn = new Button("编辑");
        editBtn.setOnAction(e -> { Milestone m = sel(); if (m != null) promptMilestone(m); });
        Button completeBtn = new Button("手动确认完成");
        completeBtn.setStyle("-fx-background-color:#16A34A;-fx-text-fill:white;-fx-font-weight:bold;");
        completeBtn.setOnAction(e -> {
            Milestone m = sel(); if (m == null) return;
            MilestoneService.MilestoneStats stats = milestoneService.getStats(m.getId());
            if (stats.stageReady) {
                Optional<ButtonType> c = new Alert(Alert.AlertType.CONFIRMATION,
                        "关联任务已全部完成，请检查阶段成果后确认完成里程碑。",
                        ButtonType.OK, ButtonType.CANCEL).showAndWait();
                if (c.isEmpty() || c.get() != ButtonType.OK) return;
            }
            milestoneService.complete(m.getId());
            status("里程碑已手动确认完成: " + m.getMilestoneName()); refresh();
        });
        Button startBtn = new Button("设为进行中");
        startBtn.setOnAction(e -> {
            Milestone m = sel(); if (m == null) return;
            milestoneService.start(m.getId()); status("里程碑已设为进行中"); refresh();
        });
        Button linkBtn = new Button("关联任务");
        linkBtn.setOnAction(e -> { Milestone m = sel(); if (m != null) promptLinks(m); });
        Button delBtn = new Button("删除");
        delBtn.setOnAction(e -> {
            Milestone m = sel(); if (m == null) return;
            Optional<ButtonType> c = new Alert(Alert.AlertType.CONFIRMATION,
                    "确定删除里程碑 [" + m.getMilestoneName() + "]？", ButtonType.OK, ButtonType.CANCEL).showAndWait();
            if (c.isPresent() && c.get() == ButtonType.OK) {
                milestoneService.delete(m.getId()); status("里程碑已删除"); refresh();
            }
        });
        javafx.scene.layout.FlowPane bar = new javafx.scene.layout.FlowPane(6, 6);
        bar.getChildren().addAll(newBtn, editBtn, completeBtn, startBtn, linkBtn, delBtn);

        hintLabel = new Label("提示：任务全部完成仅提示检查阶段成果，里程碑完成需用户手动确认。");
        hintLabel.setStyle("-fx-text-fill:#6B7280;-fx-font-size:12px;");
        hintLabel.setPadding(new Insets(0, 10, 6, 10));

        table = new TableView<>();
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        table.setPlaceholder(new Label("该项目暂无里程碑"));
        table.getColumns().addAll(
                col("阶段名称", "milestoneName", 150),
                col("状态", "status", 90),
                col("有效任务", "effectiveInfo", 100),
                col("计划日期", "plannedDate", 110),
                col("完成时间", "completedAt", 150)
        );
        table.setRowFactory(tv -> {
            javafx.scene.control.TableRow<Milestone> row = new javafx.scene.control.TableRow<>();
            row.setOnMouseClicked(e -> {
                if (e.getClickCount() == 2 && !row.isEmpty()) promptLinks(row.getItem());
            });
            return row;
        });

        root.setTop(new VBox(bar, hintLabel));
        root.setCenter(table);
    }

    private TableColumn<Milestone, Object> col(String title, String prop, int w) {
        TableColumn<Milestone, Object> c = new TableColumn<>(title);
        if ("effectiveInfo".equals(prop)) {
            c.setCellValueFactory(cell -> {
                MilestoneService.MilestoneStats st = milestoneService.getStats(cell.getValue().getId());
                javafx.beans.property.SimpleStringProperty sp =
                        new javafx.beans.property.SimpleStringProperty(
                                st.effectiveDone + "/" + st.effectiveTotal + (st.stageReady ? " ✓" : ""));
                return (javafx.beans.value.ObservableValue) sp;
            });
        } else {
            c.setCellValueFactory(new PropertyValueFactory<>(prop));
        }
        c.setPrefWidth(w);
        return c;
    }

    private Milestone sel() {
        Milestone m = table.getSelectionModel().getSelectedItem();
        if (m == null) showError("请先选择一个里程碑");
        return m;
    }

    private void refresh() {
        if (projectId > 0) {
            table.setItems(FXCollections.observableArrayList(milestoneService.listByProject(projectId)));
        }
    }

    private void promptMilestone(Milestone existing) {
        if (projectId <= 0) { showError("请先选择一个项目"); return; }
        Dialog<Milestone> dialog = new Dialog<>();
        dialog.setTitle(existing == null ? "新建里程碑" : "编辑里程碑");
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        TextField name = new TextField(existing == null ? "" : existing.getMilestoneName());
        TextArea desc = new TextArea(existing == null ? "" : (existing.getDescription() == null ? "" : existing.getDescription()));
        desc.setPrefRowCount(3);
        DatePicker planned = new DatePicker(toDate(existing == null ? null : existing.getPlannedDate()));
        ComboBox<MilestoneStatus> statusBox = new ComboBox<>(FXCollections.observableArrayList(MilestoneStatus.values()));
        statusBox.setValue(existing == null ? MilestoneStatus.PENDING : existing.getStatus());
        GridPane grid = new GridPane();
        grid.setHgap(10); grid.setVgap(8); grid.setPadding(new Insets(12));
        grid.add(new Label("阶段名称"), 0, 0); grid.add(name, 1, 0);
        grid.add(new Label("说明"), 0, 1); grid.add(desc, 1, 1);
        grid.add(new Label("计划日期"), 0, 2); grid.add(planned, 1, 2);
        grid.add(new Label("状态"), 0, 3); grid.add(statusBox, 1, 3);
        dialog.getDialogPane().setContent(grid);
        dialog.setResultConverter(bt -> {
            if (bt == ButtonType.OK) {
                Milestone m = existing == null ? new Milestone() : existing;
                m.setProjectId(projectId);
                m.setMilestoneName(name.getText().trim());
                m.setDescription(desc.getText());
                m.setPlannedDate(planned.getValue() == null ? null : planned.getValue().format(DATE_FMT));
                // 状态只能通过明确按钮改，这里保持原状态（新建为 PENDING）
                m.setStatus(existing == null ? MilestoneStatus.PENDING : existing.getStatus());
                return m;
            }
            return null;
        });
        Milestone result = dialog.showAndWait().orElse(null);
        if (result == null) return;
        try {
            if (existing == null) { milestoneService.create(result); status("里程碑已创建"); }
            else { milestoneService.update(result); status("里程碑已更新"); }
            refresh();
        } catch (Exception ex) { showError(ex.getMessage()); }
    }

    /** 关联任务弹窗：多选项目任务，保存时代替全部关联。 */
    private void promptLinks(Milestone m) {
        Dialog<List<Long>> dialog = new Dialog<>();
        dialog.setTitle("关联任务 - " + m.getMilestoneName());
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        List<Task> tasks = taskService.listByProject(projectId);
        ListView<Task> list = new ListView<>(FXCollections.observableArrayList(tasks));
        list.getSelectionModel().setSelectionMode(javafx.scene.control.SelectionMode.MULTIPLE);
        List<Long> current = milestoneService.getTasksOf(m.getId()).stream().map(Task::getId).collect(Collectors.toList());
        for (int i = 0; i < tasks.size(); i++) {
            if (current.contains(tasks.get(i).getId())) list.getSelectionModel().select(i);
        }
        list.setCellFactory(CheckBoxListCell.forListView(item -> {
            javafx.beans.property.BooleanProperty p = new javafx.beans.property.SimpleBooleanProperty(
                    list.getSelectionModel().getSelectedItems().contains(item));
            p.addListener((obs, o, n) -> { if (n) list.getSelectionModel().select(item); else list.getSelectionModel().clearSelection(tasks.indexOf(item)); });
            return p;
        }, new StringConverter<Task>() {
            public String toString(Task t) { return t.getTitle() + " [" + t.getStatus().getDisplayName() + "]"; }
            public Task fromString(String s) { return null; }
        }));
        VBox box = new VBox(8, new Label("选择关联的任务（可多选）:"), list);
        box.setPadding(new Insets(10));
        dialog.getDialogPane().setContent(box);
        dialog.setResultConverter(bt -> bt == ButtonType.OK
                ? list.getSelectionModel().getSelectedItems().stream().map(Task::getId).collect(Collectors.toList())
                : null);
        List<Long> selected = dialog.showAndWait().orElse(null);
        if (selected == null) return;
        try {
            milestoneService.setTasks(m.getId(), selected);
            status("已更新里程碑任务关联"); refresh();
        } catch (Exception ex) { showError(ex.getMessage()); }
    }

    private LocalDate toDate(String iso) {
        if (iso == null || iso.isBlank()) return null;
        try { return LocalDate.parse(iso.substring(0, 10), DATE_FMT); } catch (Exception e) { return null; }
    }

    private void status(String m) { if (statusSink != null) statusSink.accept(m); }
    private void showError(String m) { new Alert(Alert.AlertType.ERROR, m == null ? "未知错误" : m, ButtonType.OK).showAndWait(); }
}
