package com.localprojecthub.controller;

import com.localprojecthub.exception.AIException;
import com.localprojecthub.model.AISuggestion;
import com.localprojecthub.model.enums.SuggestionStatus;
import com.localprojecthub.service.AISuggestionService;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * AI 建议面板（阶段六）：三态建议列表 + 接受/忽略 + 用户确认后转正式任务。
 *
 * <p>严格遵守边界：接受建议仅改状态；转正式任务必须弹出二次确认并让用户核对标题（FR-AI-016）。</p>
 */
public class AISuggestionPanel {

    private final AISuggestionService service;
    private final Consumer<String> statusSink;
    private final BorderPane root = new BorderPane();
    private final TableView<AISuggestion> table = new TableView<>();
    private final TextArea detail = new TextArea();
    private final ComboBox<SuggestionFilter> filter = new ComboBox<>();
    private long projectId;

    private enum SuggestionFilter {
        ALL("全部"), PENDING("待处理"), ACCEPTED("已接受"), IGNORED("已忽略");
        private final String name;
        SuggestionFilter(String name) { this.name = name; }
        public String toString() { return name; }
    }

    public AISuggestionPanel(AISuggestionService service, Consumer<String> statusSink) {
        this.service = service;
        this.statusSink = statusSink;
        buildUi();
    }

    public BorderPane getRoot() { return root; }
    public void setProject(long projectId) { this.projectId = projectId; refresh(); }
    public void refresh() { load(); }

    private void buildUi() {
        Button genBtn = new Button("生成本地建议");
        genBtn.setOnAction(e -> {
            try {
                int n = service.generateNextTaskSuggestions();
                status("已生成 " + n + " 条候选建议");
                load();
            } catch (Exception ex) { error(ex.getMessage()); }
        });
        Button acceptBtn = new Button("接受");
        acceptBtn.setOnAction(e -> changeStatus(SuggestionStatus.ACCEPTED));
        Button ignoreBtn = new Button("忽略");
        ignoreBtn.setOnAction(e -> changeStatus(SuggestionStatus.IGNORED));
        Button toTaskBtn = new Button("转为正式任务…");
        toTaskBtn.setOnAction(e -> convertToTask());
        Button delBtn = new Button("删除");
        delBtn.setOnAction(e -> delete());

        filter.getItems().addAll(SuggestionFilter.values());
        filter.getSelectionModel().select(SuggestionFilter.PENDING);
        filter.setOnAction(e -> load());

        HBox spacer = new HBox();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        FlowPane bar = new FlowPane(6, 6,
                new Label("状态："), filter, spacer, genBtn, acceptBtn, ignoreBtn, toTaskBtn, delBtn);
        bar.setPadding(new Insets(8));

        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        table.setPlaceholder(new Label("暂无 AI 建议"));
        table.getColumns().addAll(
                col("标题", "title", 200),
                col("类型", "suggestionType", 110),
                col("状态", "status", 90),
                col("创建时间", "createdAt", 140));
        table.getSelectionModel().selectedItemProperty().addListener((obs, o, n) -> {
            if (n != null) detail.setText(n.getContent());
            else detail.setText("");
        });

        detail.setEditable(false);
        detail.setPrefRowCount(6);
        VBox bottom = new VBox(4, new Label("建议内容（候选，需确认）："), detail);
        bottom.setPadding(new Insets(8));

        root.setTop(bar);
        root.setCenter(new VBox(table, bottom));
    }

    @SuppressWarnings("unchecked")
    private TableColumn<AISuggestion, ?> col(String title, String prop, int w) {
        TableColumn<AISuggestion, Object> c = new TableColumn<>(title);
        c.setCellValueFactory(new PropertyValueFactory<>(prop));
        c.setPrefWidth(w);
        return c;
    }

    private void load() {
        if (projectId <= 0) { table.setItems(FXCollections.observableArrayList()); return; }
        List<AISuggestion> all = service.listByProject(projectId);
        SuggestionFilter f = filter.getSelectionModel().getSelectedItem();
        if (f != null && f != SuggestionFilter.ALL) {
            all = all.stream().filter(s -> s.getStatus() == toStatus(f)).toList();
        }
        table.setItems(FXCollections.observableArrayList(all));
    }

    private SuggestionStatus toStatus(SuggestionFilter f) {
        return switch (f) {
            case PENDING -> SuggestionStatus.PENDING;
            case ACCEPTED -> SuggestionStatus.ACCEPTED;
            case IGNORED -> SuggestionStatus.IGNORED;
            default -> null;
        };
    }

    private AISuggestion selected() {
        AISuggestion s = table.getSelectionModel().getSelectedItem();
        if (s == null) error("请先选择一条建议");
        return s;
    }

    private void changeStatus(SuggestionStatus target) {
        AISuggestion s = selected();
        if (s == null) return;
        try {
            if (target == SuggestionStatus.ACCEPTED) service.accept(s.getId());
            else service.ignore(s.getId());
            status("建议已" + (target == SuggestionStatus.ACCEPTED ? "接受" : "忽略") + "（尚未写入正式数据）");
            load();
        } catch (Exception ex) { error(ex.getMessage()); }
    }

    /** 用户确认后把建议转为正式任务：二次确认 + 让用户核对标题。 */
    private void convertToTask() {
        AISuggestion s = selected();
        if (s == null) return;
        TextArea confirm = new TextArea(s.getTitle());
        confirm.setPrefRowCount(2);
        confirm.setWrapText(true);
        Alert dlg = new Alert(Alert.AlertType.CONFIRMATION);
        dlg.setTitle("确认为正式任务");
        dlg.setHeaderText("AI 建议不会自动成为正式任务");
        dlg.setContentText("请核对任务标题（可修改）。确认后将创建一条待办任务：");
        dlg.getDialogPane().setContent(new VBox(new Label(dlg.getContentText()), confirm));
        Optional<ButtonType> r = dlg.showAndWait();
        if (r.isEmpty() || r.get() != ButtonType.OK) {
            status("已取消，未修改正式任务");
            return;
        }
        try {
            long taskId = service.acceptAsTask(s.getId(), true, confirm.getText());
            status("已创建正式任务 #" + taskId + "（进度未改变）");
            load();
        } catch (AIException ex) {
            error(ex.getMessage());
        } catch (Exception ex) {
            error(ex.getMessage());
        }
    }

    private void delete() {
        AISuggestion s = selected();
        if (s == null) return;
        Optional<ButtonType> c = new Alert(Alert.AlertType.CONFIRMATION,
                "确定删除建议 [" + s.getTitle() + "]？", ButtonType.OK, ButtonType.CANCEL).showAndWait();
        if (c.isPresent() && c.get() == ButtonType.OK) {
            try { service.delete(s.getId()); status("建议已删除"); load(); }
            catch (Exception ex) { error(ex.getMessage()); }
        }
    }

    private void status(String m) { if (statusSink != null) statusSink.accept(m); }
    private void error(String m) { new Alert(Alert.AlertType.ERROR, m == null ? "未知错误" : m, ButtonType.OK).showAndWait(); }
}
