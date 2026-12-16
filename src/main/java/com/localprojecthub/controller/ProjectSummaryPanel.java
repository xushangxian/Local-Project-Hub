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
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * 项目总结面板（阶段六落地、阶段七完善）：项目总结 7 部分独立编辑，
 * 阶段/最终/项目介绍草稿生成，预览确认后保存为正式版本并查看历史。
 *
 * <p>每次正式保存自动创建新版本；未正式保存的草稿（含 AI 草稿）不创建版本（FR-SUM-005）。</p>
 */
public class ProjectSummaryPanel {

    private final ProjectSummaryService service;
    private final ProjectSummaryVersionDao versionDao;
    private final Consumer<String> statusSink;
    private final BorderPane root = new BorderPane();
    private final ListView<ProjectSummary> list = new ListView<>();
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
        Button newBtn = new Button("新建空白总结");
        newBtn.setOnAction(e -> newSummary());
        Button stageBtn = new Button("生成阶段总结草稿");
        stageBtn.setOnAction(e -> gen(() -> service.draftStageSummary(projectId)));
        Button finalBtn = new Button("生成最终总结草稿");
        finalBtn.setOnAction(e -> gen(() -> service.draftFinalSummary(projectId)));
        Button introBtn = new Button("生成项目介绍草稿");
        introBtn.setOnAction(e -> gen(() -> service.draftProjectIntro(projectId)));
        Button editBtn = new Button("编辑所选为新版本");
        editBtn.setOnAction(e -> editSelected());
        Button historyBtn = new Button("查看历史版本");
        historyBtn.setOnAction(e -> showHistory());

        HBox spacer = new HBox();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        FlowPane bar = new FlowPane(6, 6, newBtn, stageBtn, finalBtn, introBtn, spacer, editBtn, historyBtn);
        bar.setPadding(new Insets(8));

        list.setPlaceholder(new Label("该项目暂无正式总结"));
        VBox center = new VBox(6, new Label("正式版本列表（选中后可编辑为新版本 / 查看历史）："), list);
        center.setPadding(new Insets(8));
        root.setTop(bar);
        root.setCenter(center);
    }

    /** 独立创建总结：空白 7 字段，保存为手动版本（aiGenerated=false）。 */
    private void newSummary() {
        if (projectId <= 0) { error("请先选择一个项目"); return; }
        ProjectSummary s = new ProjectSummary();
        s.setProjectId(projectId);
        s.setSummaryType(SummaryType.STAGE);
        s.setAiGenerated(false);
        editDialog(s, false);
    }

    /** AI 草稿生成后进入可编辑对话框，用户确认才保存（草稿本身不建版本）。 */
    private void gen(java.util.function.Supplier<ProjectSummary> supplier) {
        if (projectId <= 0) { error("请先选择一个项目"); return; }
        try {
            ProjectSummary s = supplier.get();
            status("已生成 AI 草稿，请审阅编辑；确认保存后才会创建正式版本");
            editDialog(s, false);
        } catch (Exception ex) { error(ex.getMessage()); }
    }

    private void editSelected() {
        ProjectSummary sel = list.getSelectionModel().getSelectedItem();
        if (sel == null) { error("请先选择一个正式版本"); return; }
        // 编辑现有版本 -> 复制字段（保留 id），保存时在同一记录上追加新版本
        ProjectSummary s = copy(sel);
        s.setId(sel.getId());
        s.setCreatedAt(sel.getCreatedAt());
        s.setUpdatedAt(sel.getUpdatedAt());
        editDialog(s, true);
    }

    /** 7 字段编辑对话框 + 保存（正式保存自动建版本）。 */
    private void editDialog(ProjectSummary s, boolean isExistingVersion) {
        Dialog<ButtonType> dlg = new Dialog<>();
        dlg.setTitle(isExistingVersion ? "编辑总结（保存为新版本）" : "项目总结编辑");
        dlg.setHeaderText("填写 7 个部分；点「保存」即正式保存并创建新版本");
        dlg.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

        ComboBox<SummaryType> typeBox = new ComboBox<>(FXCollections.observableArrayList(SummaryType.values()));
        typeBox.getSelectionModel().select(s.getSummaryType() == null ? SummaryType.STAGE : s.getSummaryType());
        TextArea background = area(s.getBackground());
        TextArea tech = area(s.getTechnologyStack());
        TextArea features = area(s.getCoreFeatures());
        TextArea process = area(s.getDevelopmentProcess());
        TextArea problems = area(s.getProblemsSolutions());
        TextArea result = area(s.getFinalResult());
        TextArea reflection = area(s.getPersonalReflection());

        GridPane grid = new GridPane();
        grid.setHgap(10); grid.setVgap(6); grid.setPadding(new Insets(12));
        int r = 0;
        grid.add(new Label("总结类型"), 0, r); grid.add(typeBox, 1, r++);
        grid.add(new Label("① 项目背景与目标"), 0, r); grid.add(background, 1, r++);
        grid.add(new Label("② 技术栈"), 0, r); grid.add(tech, 1, r++);
        grid.add(new Label("③ 核心功能"), 0, r); grid.add(features, 1, r++);
        grid.add(new Label("④ 开发过程"), 0, r); grid.add(process, 1, r++);
        grid.add(new Label("⑤ 问题及解决方案"), 0, r); grid.add(problems, 1, r++);
        grid.add(new Label("⑥ 最终成果"), 0, r); grid.add(result, 1, r++);
        grid.add(new Label("⑦ 个人收获"), 0, r); grid.add(reflection, 1, r++);
        dlg.getDialogPane().setContent(grid);

        Optional<ButtonType> r2 = dlg.showAndWait();
        if (r2.isEmpty() || r2.get() != ButtonType.OK) { status("已取消，未保存（草稿未创建版本）"); return; }

        s.setProjectId(projectId);
        s.setSummaryType(typeBox.getSelectionModel().getSelectedItem());
        s.setBackground(background.getText());
        s.setTechnologyStack(tech.getText());
        s.setCoreFeatures(features.getText());
        s.setDevelopmentProcess(process.getText());
        s.setProblemsSolutions(problems.getText());
        s.setFinalResult(result.getText());
        s.setPersonalReflection(reflection.getText());
        s.setContent(joinContent(s));

        try {
            long id;
            if (isExistingVersion && s.getId() > 0) {
                service.update(s, true);
                id = s.getId();
            } else {
                id = service.save(s, true);
            }
            status("总结已正式保存为新版本 #" + id);
            load();
        } catch (Exception ex) { error(ex.getMessage()); }
    }

    private TextArea area(String text) {
        TextArea a = new TextArea(text == null ? "" : text);
        a.setPrefRowCount(3);
        a.setWrapText(true);
        return a;
    }

    private String joinContent(ProjectSummary s) {
        StringBuilder sb = new StringBuilder();
        section(sb, "项目背景与目标", s.getBackground());
        section(sb, "技术栈", s.getTechnologyStack());
        section(sb, "核心功能", s.getCoreFeatures());
        section(sb, "开发过程", s.getDevelopmentProcess());
        section(sb, "问题及解决方案", s.getProblemsSolutions());
        section(sb, "最终成果", s.getFinalResult());
        section(sb, "个人收获", s.getPersonalReflection());
        return sb.toString();
    }

    private void section(StringBuilder sb, String label, String value) {
        sb.append("【").append(label).append("】\n")
                .append(value == null ? "" : value).append("\n\n");
    }

    private ProjectSummary copy(ProjectSummary o) {
        ProjectSummary s = new ProjectSummary();
        s.setProjectId(o.getProjectId());
        s.setSummaryType(o.getSummaryType());
        s.setBackground(o.getBackground());
        s.setTechnologyStack(o.getTechnologyStack());
        s.setCoreFeatures(o.getCoreFeatures());
        s.setDevelopmentProcess(o.getDevelopmentProcess());
        s.setProblemsSolutions(o.getProblemsSolutions());
        s.setFinalResult(o.getFinalResult());
        s.setPersonalReflection(o.getPersonalReflection());
        s.setContent(o.getContent());
        s.setAiGenerated(o.isAiGenerated());
        return s;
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
        a.setHeaderText("版本 #" + s.getId() + " 共 " + versions.size() + " 个历史版本");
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
