package com.localprojecthub.controller;

import com.localprojecthub.model.BackupInfo;
import com.localprojecthub.service.BackupService;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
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
 * 备份管理视图（阶段七）：备份列表、手动备份、自动备份配置、恢复与校验。
 */
public class BackupView {

    private final BackupService backupService;
    private final Consumer<String> statusSink;
    private final BorderPane root = new BorderPane();
    private final TableView<BackupInfo> table = new TableView<>();

    public BackupView(BackupService backupService, Consumer<String> statusSink) {
        this.backupService = backupService;
        this.statusSink = statusSink;
        buildUi();
        refresh();
    }

    public BorderPane getRoot() { return root; }
    public void refresh() { load(); }

    private void buildUi() {
        Button manualBtn = new Button("立即手动备份");
        manualBtn.setOnAction(e -> {
            try {
                BackupService.BackupResult r = backupService.createBackup(false, "手动备份");
                status("手动备份已创建: " + r.info.getFileName());
                load();
            } catch (Exception ex) { error("备份失败: " + ex.getMessage()); }
        });
        Button verifyBtn = new Button("校验所选备份");
        verifyBtn.setOnAction(e -> {
            BackupInfo b = selected();
            if (b == null) return;
            boolean ok = backupService.verifyBackup(b.getFileName());
            new Alert(ok ? Alert.AlertType.INFORMATION : Alert.AlertType.ERROR,
                    ok ? "备份校验通过（SHA-256 匹配）" : "备份校验失败：文件可能已损坏", ButtonType.OK).showAndWait();
            load();
        });
        Button restoreBtn = new Button("恢复所选备份…");
        restoreBtn.setOnAction(e -> restore());
        Button delBtn = new Button("删除备份文件");
        delBtn.setOnAction(e -> deleteBackup());
        Button scopeBtn = new Button("备份范围说明");
        scopeBtn.setOnAction(e -> new Alert(Alert.AlertType.INFORMATION,
                backupService.backupScopeNotice(), ButtonType.OK).showAndWait());

        HBox spacer = new HBox();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        FlowPane bar = new FlowPane(6, 6, manualBtn, verifyBtn, restoreBtn, delBtn, spacer, scopeBtn);
        bar.setPadding(new Insets(8));

        Label hint = new Label("提示：自动备份的开关在「设置」页配置；手动备份永久保留，自动备份仅保留最近 30 份。");
        hint.setStyle("-fx-text-fill:#666;");

        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        table.setPlaceholder(new Label("暂无备份"));
        table.getColumns().addAll(
                col("文件名", "fileName", 260),
                col("类型", "backupType", 100),
                col("创建时间", "createdAt", 160),
                col("版本", "schemaVersion", 70),
                col("大小(字节)", "sizeBytes", 100),
                col("校验", "valid", 70),
                col("备注", "note", 160));
        VBox top = new VBox(6, bar, new HBox(hint));
        top.setPadding(new Insets(0, 0, 6, 0));

        root.setTop(top);
        root.setCenter(table);
    }

    @SuppressWarnings("unchecked")
    private TableColumn<BackupInfo, ?> col(String title, String prop, int w) {
        TableColumn<BackupInfo, Object> c = new TableColumn<>(title);
        c.setCellValueFactory(new PropertyValueFactory<>(prop));
        c.setPrefWidth(w);
        return c;
    }

    private BackupInfo selected() {
        BackupInfo b = table.getSelectionModel().getSelectedItem();
        if (b == null) error("请先选择一条备份");
        return b;
    }

    private void load() {
        List<BackupInfo> backups = backupService.listBackups();
        table.setItems(FXCollections.observableArrayList(backups));
    }

    /** 恢复：明确确认提示 + 恢复前保护说明（FR-BACKUP-004/005）。 */
    private void restore() {
        BackupInfo b = selected();
        if (b == null) return;
        if (!b.isValid()) {
            error("该备份校验未通过，不能用于恢复");
            return;
        }
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
        confirm.setTitle("确认恢复数据库");
        confirm.setHeaderText("恢复将用备份数据完整替换当前数据库");
        confirm.setContentText("恢复前系统会自动为当前数据库创建安全备份。此操作不支持部分恢复，确定继续吗？\n\n"
                + "备份文件：" + b.getFileName() + "\n创建时间：" + b.getCreatedAt());
        Optional<ButtonType> r = confirm.showAndWait();
        if (r.isEmpty() || r.get() != ButtonType.OK) {
            status("已取消恢复");
            return;
        }
        try {
            backupService.restore(b.getFileName(), true);
            new Alert(Alert.AlertType.INFORMATION,
                    "数据库恢复成功，应用将使用恢复后的数据。", ButtonType.OK).showAndWait();
            status("数据库已从备份恢复");
            load();
        } catch (Exception ex) {
            error("恢复失败：" + ex.getMessage() + "。原数据库与安全备份已保留。");
        }
    }

    private void deleteBackup() {
        BackupInfo b = selected();
        if (b == null) return;
        Optional<ButtonType> c = new Alert(Alert.AlertType.CONFIRMATION,
                "确定删除备份文件 [" + b.getFileName() + "]？\n仅删除备份文件，不会影响项目源代码或外部资料。",
                ButtonType.OK, ButtonType.CANCEL).showAndWait();
        if (c.isPresent() && c.get() == ButtonType.OK) {
            try { backupService.deleteBackup(b.getFileName()); status("备份文件已删除"); load(); }
            catch (Exception ex) { error(ex.getMessage()); }
        }
    }

    private void status(String m) { if (statusSink != null) statusSink.accept(m); }
    private void error(String m) { new Alert(Alert.AlertType.ERROR, m == null ? "未知错误" : m, ButtonType.OK).showAndWait(); }
}
