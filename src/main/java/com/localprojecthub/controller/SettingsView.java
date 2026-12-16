package com.localprojecthub.controller;

import com.localprojecthub.model.enums.AIProviderType;
import com.localprojecthub.service.SettingsService;
import javafx.geometry.Insets;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;

import java.util.function.Consumer;

/**
 * 系统设置视图（阶段七）：应用偏好、自动备份开关、AI 偏好、API Key 状态与数据目录展示。
 */
public class SettingsView {

    private final SettingsService settings;
    private final Consumer<String> statusSink;
    private final BorderPane root = new BorderPane();
    private final CheckBox autoBackup = new CheckBox("启用每日自动备份（每天首次启动检查一次，最多一次）");
    private final ComboBox<String> defaultView = new ComboBox<>();
    private final ComboBox<AIProviderType> aiProvider = new ComboBox<>();
    private final TextField dataDir = new TextField();
    private final TextField dbFile = new TextField();
    private final TextField backupsDir = new TextField();
    private final Label apiKeyState = new Label();

    public SettingsView(SettingsService settings, Consumer<String> statusSink) {
        this.settings = settings;
        this.statusSink = statusSink;
        buildUi();
        load();
    }

    public BorderPane getRoot() { return root; }
    public void refresh() { load(); }

    private void buildUi() {
        defaultView.getItems().addAll("CARD", "TABLE");
        aiProvider.getItems().addAll(AIProviderType.values());

        Button saveBtn = new Button("保存设置");
        saveBtn.setOnAction(e -> {
            try {
                settings.setAutoBackupEnabled(autoBackup.isSelected());
                settings.setDefaultProjectView(defaultView.getSelectionModel().getSelectedItem());
                AIProviderType t = aiProvider.getSelectionModel().getSelectedItem();
                if (t != null) settings.setAiProvider(t);
                status("设置已保存");
            } catch (Exception ex) { error(ex.getMessage()); }
        });
        Button refreshKeyBtn = new Button("刷新 API Key 状态");
        refreshKeyBtn.setOnAction(e -> { updateKeyState(); status("API Key 状态已刷新"); });

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(10);
        grid.setPadding(new Insets(18));
        int r = 0;
        Label section1 = new Label("应用偏好");
        section1.setStyle("-fx-font-weight:bold;-fx-font-size:15px;");
        grid.add(section1, 0, r++, 2, 1);
        grid.add(autoBackup, 0, r++, 2, 1);
        grid.add(new Label("项目列表默认视图"), 0, r);
        grid.add(defaultView, 1, r++);
        grid.add(new Label("AI 首选方式"), 0, r);
        grid.add(aiProvider, 1, r++);

        Label section2 = new Label("安全与数据");
        section2.setStyle("-fx-font-weight:bold;-fx-font-size:15px;");
        grid.add(new Label(""), 0, r++);
        grid.add(section2, 0, r++, 2, 1);
        grid.add(new Label("API Key 状态"), 0, r);
        grid.add(apiKeyState, 1, r++);
        grid.add(refreshKeyBtn, 1, r++);
        grid.add(new Label("数据目录"), 0, r);
        grid.add(dataDir, 1, r++);
        grid.add(new Label("数据库文件"), 0, r);
        grid.add(dbFile, 1, r++);
        grid.add(new Label("备份目录"), 0, r);
        grid.add(backupsDir, 1, r++);
        grid.add(saveBtn, 1, r++);

        Label note = new Label("说明：备份仅包含核心管理数据，不含项目源代码、外部资料与 AI API Key。");
        note.setStyle("-fx-text-fill:#666;");
        VBox content = new VBox(grid, note);
        content.setPadding(new Insets(8));
        root.setCenter(content);
    }

    private void load() {
        autoBackup.setSelected(settings.isAutoBackupEnabled());
        String view = settings.getDefaultProjectView();
        defaultView.getSelectionModel().select(view == null ? "CARD" : view);
        aiProvider.getSelectionModel().select(settings.getAiProvider());
        dataDir.setText(String.valueOf(settings.dataDir()));
        dbFile.setText(String.valueOf(settings.databaseFile()));
        backupsDir.setText(String.valueOf(settings.backupsDir()));
        setEditable(dataDir); setEditable(dbFile); setEditable(backupsDir);
        updateKeyState();
    }

    private void setEditable(TextField f) { f.setEditable(false); f.setStyle("-fx-opacity:1;"); }

    private void updateKeyState() {
        apiKeyState.setText(settings.isApiKeyConfigured()
                ? "已配置（值不显示，保存在 Windows 凭据保险库）"
                : "未配置（手动粘贴模式仍可用）");
    }

    private void status(String m) { if (statusSink != null) statusSink.accept(m); }
    private void error(String m) { new Alert(Alert.AlertType.ERROR, m == null ? "未知错误" : m, ButtonType.OK).showAndWait(); }
}
