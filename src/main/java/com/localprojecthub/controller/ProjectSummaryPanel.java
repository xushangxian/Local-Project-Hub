package com.localprojecthub.controller;

import com.localprojecthub.dao.ProjectSummaryVersionDao;
import com.localprojecthub.database.DatabaseManager;
import com.localprojecthub.model.ProjectSummary;
import com.localprojecthub.model.ProjectSummaryVersion;
import com.localprojecthub.model.enums.SummaryType;
import com.localprojecthub.service.ProjectSummaryService;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TextArea;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * 项目总结面板（阶段六）：阶段总结 / 最终总结 / 项目介绍候选生成，预览编辑后确认保存，
 * 并查看正式版本与历史版本。
 */
public class ProjectSummaryPanel {

    private final ProjectSummaryService service;
    private final ProjectSummaryVersionDao versionDao;
    private final Consumer<String> statusSink;
    private final BorderPane root = new BorderPane();
    private final TextArea editor = new TextArea();
    private final ListView<ProjectSummary> list = new ListView<>();
    private ProjectSummary draft;
    private long projectId;

    public ProjectSummaryPanel(ProjectSummaryService service, DatabaseManager db, Consumer<String> statusSink) {
        this.service = service;
        this.versionDao = new ProjectSummaryVersionDao(db);
        this.statusSink = statusSink;
        buildUi();
    }

    public BorderPane getRoot() { return root; }
    public void setProject(long projectId) { this.projectId = projectId; refresh(); }
    public void refresh() { load(); }

    private void buildUi() {
        Button stageBtn = new Button("生成阶段总结草稿");
        stageBtn.setOnAction(e -> gen(() -> service.draftStageSummary(projectId)));
        Button finalBtn = new Button("生成最终总结草稿");
        finalBtn.setOnAction(e -> gen(() -> service.draftFinalSummary(projectId)));
        Button introBtn = new Button("生成项目介绍草稿");
        introBtn.setOnAction(e -> gen(() -> service.draftProjectIntro(projectId)));
        Button saveBtn = new Button("预览并确认保存");
        saveBtn.setOnAction(e -> save());
        Button historyBtn = new Button("查看历史版本");
        historyBtn.setOnAction(e -> showHistory());

        HBox spacer = new HBox();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        FlowPane bar = new FlowPane(6, 6, stageBtn, finalBtn, introBtn, spacer, saveBtn, historyBtn);
        bar.setPadding(new Insets(8));

        editor.setPromptText("生成的总结在此预览/编辑，确认后才保存为正式版本");
        editor.setPrefRowCount(14);
        editor.setWrapText(true);
        list.setPlaceholder(new Label("该项目暂无正式总结"));

        VBox left = new VBox(6, new Label("草稿（可编辑）："), editor);
        left.setPadding(new Insets(8));
        VBox right = new VBox(6, new Label("正式版本列表："), list);
        right.setPadding(new Insets(8));
        HBox center = new HBox(8, left, right);
        center.setPrefSize(900, 520);

        root.setTop(bar);
        root.setCenter(center);
    }

    private void gen(java.util.function.Supplier<ProjectSummary> supplier) {
        if (projectId <= 0) { error("请先选择一个项目"); return; }
        try {
            draft = supplier.get();
            editor.setText(draft.getContent());
            status("已生成候选草稿，请审阅编辑后再确认保存");
        } catch (Exception ex) { error(ex.getMessage()); }
    }

    private void save() {
        if (draft == null) { error("请先生成草稿"); return; }
        if (editor.getText() == null || editor.getText().isBlank()) { error("总结内容不能为空"); return; }
        draft.setContent(editor.getText());
        Alert dlg = new Alert(Alert.AlertType.CONFIRMATION);
        dlg.setTitle("确认保存总结");
        dlg.setHeaderText("AI 生成的总结必须经你确认才会保存为正式版本");
        TextArea pv = new TextArea(editor.getText());
        pv.setEditable(false);
        pv.setPrefRowCount(14);
        dlg.getDialogPane().setContent(new VBox(new Label("预览："), pv));
        Optional<ButtonType> r = dlg.showAndWait();
        if (r.isEmpty() || r.get() != ButtonType.OK) { status("已取消，未保存"); return; }
        try {
            long id;
            boolean exists = draft.getId() > 0;
            if (exists) { service.update(draft, true); id = draft.getId(); }
            else { id = service.save(draft, true); }
            draft.setId(id);
            status("总结已保存为正式版本 #" + id);
            load();
        } catch (Exception ex) { error(ex.getMessage()); }
    }

    private void showHistory() {
        ProjectSummary s = list.getSelectionModel().getSelectedItem();
        if (s == null) { error("请先选择一个正式版本"); return; }
        List<ProjectSummaryVersion> versions = versionDao.findBySummary(s.getId());
        StringBuilder sb = new StringBuilder();
        for (ProjectSummaryVersion v : versions) {
            sb.append("版本 ").append(v.getVersionNo())
                    .append("（").append(v.isAiGenerated() ? "AI 生成" : "手动")
                    .append("，").append(v.getCreatedAt()).append("）\n")
                    .append(v.getContent() == null ? "" : v.getContent())
                    .append("\n\n");
        }
        TextArea ta = new TextArea(sb.toString());
        ta.setEditable(false);
        ta.setPrefRowCount(20);
        Alert a = new Alert(Alert.AlertType.INFORMATION);
        a.setTitle("总结历史版本");
        a.setHeaderText("版本 " + s.getId() + " 共 " + versions.size() + " 个历史版本");
        a.getDialogPane().setContent(ta);
        a.showAndWait();
    }

    private void load() {
        if (projectId <= 0) { list.setItems(FXCollections.observableArrayList()); return; }
        list.setItems(FXCollections.observableArrayList(service.listByProject(projectId)));
    }

    private void status(String m) { if (statusSink != null) statusSink.accept(m); }
    private void error(String m) { new Alert(Alert.AlertType.ERROR, m == null ? "未知错误" : m, ButtonType.OK).showAndWait(); }
}
