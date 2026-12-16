package com.localprojecthub.controller;

import com.localprojecthub.ai.AICollaborationDraft;
import com.localprojecthub.ai.AIRequestPreview;
import com.localprojecthub.exception.AIException;
import com.localprojecthub.model.AISuggestion;
import com.localprojecthub.model.enums.AIProviderType;
import com.localprojecthub.service.AIAssistantService;
import com.localprojecthub.service.AICollaborationService;
import com.localprojecthub.service.AISuggestionService;
import javafx.geometry.Insets;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * AI 智能分析面板（阶段六）：手动粘贴对话整理为草稿、进度分析、服务商配置。
 *
 * <p>所有生成内容都先进入预览/编辑区，经用户确认才保存为正式数据；在线请求发送前
 * 展示内容、服务商与文件信息并征得确认（EX-016）。</p>
 */
public class AIAnalysisPanel {

    private final AIAssistantService assistant;
    private final AICollaborationService collaboration;
    private final AISuggestionService suggestion;
    private final Consumer<String> statusSink;
    private final BorderPane root = new BorderPane();
    private final TextArea pasteInput = new TextArea();
    private final TextArea draftArea = new TextArea();
    private final TextArea promptArea = new TextArea();
    private final ComboBox<AIProviderType> providerCombo = new ComboBox<>();
    private final TextField baseUrl = new TextField();
    private final TextField model = new TextField();
    private final PasswordField apiKey = new PasswordField();
    private long projectId;
    private AICollaborationDraft currentDraft;

    public AIAnalysisPanel(AIAssistantService assistant, AICollaborationService collaboration,
                           AISuggestionService suggestion, Consumer<String> statusSink) {
        this.assistant = assistant;
        this.collaboration = collaboration;
        this.suggestion = suggestion;
        this.statusSink = statusSink;
        buildUi();
        loadConfig();
    }

    public BorderPane getRoot() { return root; }
    public void setProject(long projectId) { this.projectId = projectId; }

    private void buildUi() {
        TabPane tabs = new TabPane();

        // --- 对话整理 ---
        pasteInput.setPromptText("粘贴 AI 对话内容或摘要…");
        pasteInput.setPrefRowCount(8);
        pasteInput.setWrapText(true);
        Button organizeBtn = new Button("整理为结构化草稿");
        organizeBtn.setOnAction(e -> organize());
        draftArea.setPromptText("整理结果可在此编辑；确认后才保存为正式开发日志");
        draftArea.setPrefRowCount(10);
        draftArea.setWrapText(true);
        Button saveDraftBtn = new Button("预览并确认保存为开发日志");
        saveDraftBtn.setOnAction(e -> saveDraft());
        VBox collab = new VBox(8,
                new Label("① 粘贴 AI 对话（手动模式，无需 API Key）"), pasteInput, organizeBtn,
                new Label("② 整理草稿（可编辑）"), draftArea, saveDraftBtn);
        collab.setPadding(new Insets(12));

        // --- 智能分析 ---
        promptArea.setPromptText("分析提示词（可选）；进度分析使用本地数据，无需联网");
        promptArea.setPrefRowCount(3);
        promptArea.setWrapText(true);
        Button progressBtn = new Button("生成本地进度分析建议");
        progressBtn.setOnAction(e -> {
            if (projectId <= 0) { error("请先选择一个项目"); return; }
            try {
                AISuggestion s = suggestion.generateProgressAnalysis(projectId);
                new Alert(Alert.AlertType.INFORMATION,
                        "已生成候选分析（待处理），请在「AI 建议」页签查看：\n\n" + s.getContent(),
                        ButtonType.OK).showAndWait();
                status("已生成进度分析候选建议");
            } catch (Exception ex) { error(ex.getMessage()); }
        });
        Button onlineBtn = new Button("在线生成（发送前确认）");
        onlineBtn.setOnAction(e -> onlineGenerate());
        VBox analysis = new VBox(8,
                new Label("本地分析（基于项目数据，候选建议）"), progressBtn,
                new Label("在线生成"), promptArea, onlineBtn);
        analysis.setPadding(new Insets(12));

        // --- 配置 ---
        providerCombo.getItems().addAll(AIProviderType.values());
        providerCombo.getSelectionModel().select(AIProviderType.MANUAL_PASTE);
        Button saveCfgBtn = new Button("保存配置");
        saveCfgBtn.setOnAction(e -> saveConfig());
        Button saveKeyBtn = new Button("保存 API Key 到凭据保险库");
        saveKeyBtn.setOnAction(e -> saveKey());
        Button delKeyBtn = new Button("删除已存 API Key");
        delKeyBtn.setOnAction(e -> {
            try { assistant.deleteApiKey(currentProviderId()); status("API Key 已删除"); }
            catch (Exception ex) { error(ex.getMessage()); }
        });
        Button testKeyBtn = new Button("检查是否已配置 Key");
        testKeyBtn.setOnAction(e -> {
            boolean ok = assistant.hasApiKey(currentProviderId());
            new Alert(Alert.AlertType.INFORMATION, ok ? "已配置 API Key" : "未配置 API Key", ButtonType.OK).showAndWait();
        });
        GridPane grid = new GridPane();
        grid.setHgap(10); grid.setVgap(8); grid.setPadding(new Insets(12));
        int r = 0;
        grid.add(new Label("AI 方式"), 0, r); grid.add(providerCombo, 1, r++);
        grid.add(new Label("API 基址"), 0, r); grid.add(baseUrl, 1, r++);
        grid.add(new Label("模型"), 0, r); grid.add(model, 1, r++);
        grid.add(new Label("API Key（不入库）"), 0, r); grid.add(apiKey, 1, r++);
        grid.add(saveCfgBtn, 1, r);
        grid.add(saveKeyBtn, 1, ++r);
        grid.add(testKeyBtn, 1, ++r);
        grid.add(delKeyBtn, 1, ++r);
        VBox config = new VBox(grid);

        tabs.getTabs().addAll(
                new Tab("对话整理", collab),
                new Tab("智能分析", analysis),
                new Tab("服务商配置", config));
        root.setCenter(tabs);
    }

    private void organize() {
        try {
            currentDraft = collaboration.organize(pasteInput.getText());
            draftArea.setText(currentDraft.asText());
            status("已整理为草稿，请审阅编辑后再确认保存");
        } catch (AIException ex) { error(ex.getMessage()); }
    }

    private void saveDraft() {
        if (projectId <= 0) { error("请先选择一个项目"); return; }
        if (currentDraft == null) { error("请先整理对话生成草稿"); return; }
        // 把编辑后的文本回填到草稿的开发摘要，作为可确认的预览
        currentDraft.setDevelopmentSummary(draftArea.getText());
        Alert dlg = new Alert(Alert.AlertType.CONFIRMATION);
        dlg.setTitle("确认保存");
        dlg.setHeaderText("AI 整理结果必须经你确认才会写入正式开发日志");
        TextArea preview = new TextArea(draftArea.getText());
        preview.setEditable(false);
        preview.setPrefRowCount(12);
        dlg.getDialogPane().setContent(new VBox(new Label("预览："), preview));
        Optional<ButtonType> r = dlg.showAndWait();
        if (r.isEmpty() || r.get() != ButtonType.OK) { status("已取消，未写入正式数据"); return; }
        try {
            long id = collaboration.saveAsDevelopmentLog(projectId, currentDraft, true);
            status("已保存为正式开发日志 #" + id + "（来源：AI 辅助整理）");
        } catch (Exception ex) { error(ex.getMessage()); }
    }

    /** 在线生成：构建预览 -> 展示内容/服务商/文件 -> 用户确认 -> 发送。 */
    private void onlineGenerate() {
        AIProviderType type = providerCombo.getSelectionModel().getSelectedItem();
        if (type == null) type = AIProviderType.MANUAL_PASTE;
        assistant.setPreferredProvider(type);
        if (type != AIProviderType.ONLINE_API) {
            status("当前为「" + type.getDisplayName() + "」模式；在线生成请切换到在线 API 并配置 Key");
            return;
        }
        String prompt = promptArea.getText();
        if (prompt == null || prompt.isBlank()) { error("请输入发送内容"); return; }
        AIRequestPreview preview = assistant.buildPreview(prompt, new ArrayList<>());
        Alert dlg = new Alert(Alert.AlertType.CONFIRMATION);
        dlg.setTitle("发送前确认");
        dlg.setHeaderText("请确认发送内容与目标服务商");
        TextArea pv = new TextArea(preview.asText());
        pv.setEditable(false);
        pv.setPrefRowCount(14);
        dlg.getDialogPane().setContent(new VBox(new Label(preview.asText().split("\n")[0]), pv));
        Optional<ButtonType> r = dlg.showAndWait();
        if (r.isEmpty() || r.get() != ButtonType.OK) { status("已取消，未发送任何内容"); return; }
        try {
            String result = assistant.generate(prompt, new ArrayList<>());
            new Alert(Alert.AlertType.INFORMATION, "AI 候选结果（未保存，需确认）：\n\n" + result, ButtonType.OK).showAndWait();
            status("已获取 AI 候选结果，请审阅后再决定是否保存");
        } catch (AIException ex) {
            error("在线 AI 调用失败：" + ex.getMessage());
        }
    }

    private void loadConfig() {
        var cfg = assistant.loadConfig();
        baseUrl.setText(cfg.getBaseUrl());
        model.setText(cfg.getModel());
        providerCombo.getSelectionModel().select(assistant.getPreferredProvider());
        apiKey.clear();
    }

    private void saveConfig() {
        try {
            var cfg = assistant.loadConfig();
            cfg.setBaseUrl(baseUrl.getText().trim());
            cfg.setModel(model.getText().trim());
            assistant.saveConfig(cfg);
            AIProviderType t = providerCombo.getSelectionModel().getSelectedItem();
            if (t != null) assistant.setPreferredProvider(t);
            status("AI 配置已保存（API Key 不入库）");
        } catch (Exception ex) { error(ex.getMessage()); }
    }

    private void saveKey() {
        String key = apiKey.getText();
        if (key == null || key.isBlank()) { error("请输入 API Key"); return; }
        try {
            assistant.saveApiKey(currentProviderId(), key);
            apiKey.clear();
            status("API Key 已保存到凭据保险库（不入库/不入备份）");
        } catch (AIException ex) {
            error(ex.getMessage() + "；你仍可使用手动粘贴模式");
        }
    }

    private String currentProviderId() {
        return assistant.loadConfig().getProviderId();
    }

    private void status(String m) { if (statusSink != null) statusSink.accept(m); }
    private void error(String m) { new Alert(Alert.AlertType.ERROR, m == null ? "未知错误" : m, ButtonType.OK).showAndWait(); }
}
