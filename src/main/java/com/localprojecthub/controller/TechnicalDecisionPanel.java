package com.localprojecthub.controller;

import com.localprojecthub.model.TechnicalDecision;
import com.localprojecthub.service.TechnicalDecisionService;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;

import java.util.Optional;
import java.util.function.Consumer;

/**
 * 技术决策面板（阶段四）：选型背景、候选方案对比与最终结论记录。
 */
public class TechnicalDecisionPanel {

    private final TechnicalDecisionService decisionService;
    private final Consumer<String> statusSink;
    private final BorderPane root = new BorderPane();
    private TableView<TechnicalDecision> table;
    private long projectId;

    public TechnicalDecisionPanel(TechnicalDecisionService decisionService, Consumer<String> statusSink) {
        this.decisionService = decisionService;
        this.statusSink = statusSink;
        buildUi();
    }

    public BorderPane getRoot() { return root; }

    public void setProject(long projectId) {
        this.projectId = projectId;
        refresh();
    }

    private void buildUi() {
        Button addBtn = new Button("新建决策");
        addBtn.setOnAction(e -> promptDecision(null));
        Button editBtn = new Button("编辑");
        editBtn.setOnAction(e -> { TechnicalDecision d = sel(); if (d != null) promptDecision(d); });
        Button viewBtn = new Button("查看详情");
        viewBtn.setOnAction(e -> { TechnicalDecision d = sel(); if (d != null) showDetail(d); });
        Button deleteBtn = new Button("删除");
        deleteBtn.setOnAction(e -> {
            TechnicalDecision d = sel();
            if (d == null) return;
            Optional<ButtonType> c = new Alert(Alert.AlertType.CONFIRMATION,
                    "确定删除决策 [" + d.getTitle() + "]？", ButtonType.OK, ButtonType.CANCEL).showAndWait();
            if (c.isPresent() && c.get() == ButtonType.OK) {
                try { decisionService.delete(d.getId()); status("决策已删除"); refresh(); }
                catch (Exception ex) { showError(ex.getMessage()); }
            }
        });
        FlowPane bar = new FlowPane(6, 6, addBtn, editBtn, viewBtn, deleteBtn);
        bar.setPadding(new Insets(8));

        table = new TableView<>();
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        table.setPlaceholder(new Label("该项目暂无技术决策"));
        table.getColumns().addAll(
                col("标题", "title", 180),
                col("最终结论", "finalDecision", 300),
                col("创建时间", "createdAt", 140)
        );
        root.setTop(bar);
        root.setCenter(table);
    }

    @SuppressWarnings("unchecked")
    private TableColumn<TechnicalDecision, ?> col(String title, String prop, int w) {
        TableColumn<TechnicalDecision, Object> c = new TableColumn<>(title);
        c.setCellValueFactory(new PropertyValueFactory<>(prop));
        c.setPrefWidth(w);
        return c;
    }

    private TechnicalDecision sel() {
        TechnicalDecision d = table.getSelectionModel().getSelectedItem();
        if (d == null) showError("请先选择一条决策");
        return d;
    }

    private void refresh() {
        if (projectId > 0) {
            table.setItems(FXCollections.observableArrayList(decisionService.listByProject(projectId)));
        }
    }

    private void promptDecision(TechnicalDecision existing) {
        if (projectId <= 0) { showError("请先选择一个项目"); return; }
        Dialog<TechnicalDecision> dialog = new Dialog<>();
        dialog.setTitle(existing == null ? "新建技术决策" : "编辑技术决策");
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

        TextField title = new TextField(nvl(existing == null ? null : existing.getTitle()));
        TextField background = new TextField(nvl(existing == null ? null : existing.getBackground()));
        TextArea problem = new TextArea(nvl(existing == null ? null : existing.getProblemDescription()));
        TextArea candidates = new TextArea(nvl(existing == null ? null : existing.getCandidateSolutions()));
        TextArea pros = new TextArea(nvl(existing == null ? null : existing.getAdvantages()));
        TextArea cons = new TextArea(nvl(existing == null ? null : existing.getDisadvantages()));
        TextField finalDecision = new TextField(nvl(existing == null ? null : existing.getFinalDecision()));
        TextArea reason = new TextArea(nvl(existing == null ? null : existing.getDecisionReason()));
        TextArea[] areas = {problem, candidates, pros, cons, reason};
        for (TextArea a : areas) a.setPrefRowCount(3);

        GridPane grid = new GridPane();
        grid.setHgap(10); grid.setVgap(6); grid.setPadding(new Insets(12));
        int r = 0;
        grid.add(new Label("决策标题"), 0, r); grid.add(title, 1, r++);
        grid.add(new Label("背景"), 0, r); grid.add(background, 1, r++);
        grid.add(new Label("问题描述"), 0, r); grid.add(problem, 1, r++);
        grid.add(new Label("候选方案"), 0, r); grid.add(candidates, 1, r++);
        grid.add(new Label("优点"), 0, r); grid.add(pros, 1, r++);
        grid.add(new Label("缺点"), 0, r); grid.add(cons, 1, r++);
        grid.add(new Label("最终结论"), 0, r); grid.add(finalDecision, 1, r++);
        grid.add(new Label("决策理由"), 0, r); grid.add(reason, 1, r++);
        dialog.getDialogPane().setContent(grid);

        dialog.setResultConverter(bt -> {
            if (bt == ButtonType.OK) {
                TechnicalDecision d = existing == null ? new TechnicalDecision() : existing;
                d.setProjectId(projectId);
                d.setTitle(title.getText().trim());
                d.setBackground(background.getText());
                d.setProblemDescription(problem.getText());
                d.setCandidateSolutions(candidates.getText());
                d.setAdvantages(pros.getText());
                d.setDisadvantages(cons.getText());
                d.setFinalDecision(finalDecision.getText().trim());
                d.setDecisionReason(reason.getText());
                return d;
            }
            return null;
        });
        TechnicalDecision result = dialog.showAndWait().orElse(null);
        if (result == null) return;
        try {
            if (existing == null) { decisionService.create(result); status("决策已创建"); }
            else { decisionService.update(result); status("决策已更新"); }
            refresh();
        } catch (Exception ex) {
            showError(ex.getMessage());
        }
    }

    private void showDetail(TechnicalDecision d) {
        StringBuilder sb = new StringBuilder();
        sb.append("标题：").append(d.getTitle()).append("\n\n");
        append(sb, "背景", d.getBackground());
        append(sb, "问题", d.getProblemDescription());
        append(sb, "候选方案", d.getCandidateSolutions());
        append(sb, "优点", d.getAdvantages());
        append(sb, "缺点", d.getDisadvantages());
        append(sb, "最终结论", d.getFinalDecision());
        append(sb, "决策理由", d.getDecisionReason());
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle("决策详情");
        alert.setHeaderText(d.getTitle());
        TextArea ta = new TextArea(sb.toString());
        ta.setEditable(false);
        ta.setPrefRowCount(16);
        ta.setPrefColumnCount(60);
        alert.getDialogPane().setContent(ta);
        alert.showAndWait();
    }

    private void append(StringBuilder sb, String label, String value) {
        sb.append("【").append(label).append("】\n").append(nvl(value)).append("\n\n");
    }

    private String nvl(String s) { return s == null ? "" : s; }
    private void status(String m) { if (statusSink != null) statusSink.accept(m); }
    private void showError(String m) {
        new Alert(Alert.AlertType.ERROR, m == null ? "未知错误" : m, ButtonType.OK).showAndWait();
    }
}
