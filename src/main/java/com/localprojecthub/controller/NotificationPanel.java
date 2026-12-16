package com.localprojecthub.controller;

import com.localprojecthub.model.Notification;
import com.localprojecthub.service.NotificationService;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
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
import javafx.scene.layout.Region;

import java.util.Optional;
import java.util.function.Consumer;

/**
 * 通知中心面板（阶段五，SRS FR-NOTICE-007）：仅应用内通知列表，
 * 支持单条标记已读、全部已读、删除与立即检查。
 */
public class NotificationPanel {

    private final NotificationService notificationService;
    private final Consumer<String> statusSink;
    private final BorderPane root = new BorderPane();
    private TableView<Notification> table;
    private Label unreadLabel;

    public NotificationPanel(NotificationService notificationService, Consumer<String> statusSink) {
        this.notificationService = notificationService;
        this.statusSink = statusSink;
        buildUi();
        refresh();
    }

    public BorderPane getRoot() { return root; }

    private void buildUi() {
        Label title = new Label("通知中心");
        title.setStyle("-fx-font-size:20px;-fx-font-weight:bold;");
        unreadLabel = new Label("未读：0");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button markReadBtn = new Button("标记已读");
        markReadBtn.setOnAction(e -> {
            Notification n = sel();
            if (n == null) return;
            try {
                if (notificationService.markRead(n.getId())) {
                    status("通知已标记为已读");
                    refresh();
                } else {
                    status("该通知已是已读状态");
                }
            } catch (Exception ex) { showError(ex.getMessage()); }
        });
        Button markAllBtn = new Button("全部已读");
        markAllBtn.setOnAction(e -> {
            try {
                int n = notificationService.markAllRead();
                status("已将 " + n + " 条通知标记为已读");
                refresh();
            } catch (Exception ex) { showError(ex.getMessage()); }
        });
        Button deleteBtn = new Button("删除");
        deleteBtn.setOnAction(e -> {
            Notification n = sel();
            if (n == null) return;
            Optional<ButtonType> c = new Alert(Alert.AlertType.CONFIRMATION,
                    "确定删除该通知？", ButtonType.OK, ButtonType.CANCEL).showAndWait();
            if (c.isPresent() && c.get() == ButtonType.OK) {
                try { notificationService.delete(n.getId()); status("通知已删除"); refresh(); }
                catch (Exception ex) { showError(ex.getMessage()); }
            }
        });
        Button checkBtn = new Button("立即检查");
        checkBtn.setOnAction(e -> {
            try {
                NotificationService.CheckResult r = notificationService.checkAndGenerate();
                status(r.failed ? ("检查失败：" + r.errorMessage)
                        : ("检查完成：新增 " + r.created + "，清理 " + r.removed));
                refresh();
            } catch (Exception ex) { showError(ex.getMessage()); }
        });

        HBox top = new HBox(8, title, spacer, unreadLabel, checkBtn, markReadBtn, markAllBtn, deleteBtn);
        top.setAlignment(Pos.CENTER_LEFT);
        top.setPadding(new Insets(14, 18, 10, 18));

        table = new TableView<>();
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        table.setPlaceholder(new Label("暂无通知"));
        table.getColumns().addAll(
                col("状态", "read", 60),
                col("类型", "notificationType", 110),
                col("标题", "title", 220),
                col("内容", "content", 320),
                col("创建时间", "createdAt", 150)
        );
        root.setTop(top);
        root.setCenter(table);
    }

    @SuppressWarnings("unchecked")
    private TableColumn<Notification, ?> col(String title, String prop, int w) {
        TableColumn<Notification, Object> c = new TableColumn<>(title);
        c.setCellValueFactory(new PropertyValueFactory<>(prop));
        c.setPrefWidth(w);
        return c;
    }

    private Notification sel() {
        Notification n = table.getSelectionModel().getSelectedItem();
        if (n == null) showError("请先选择一条通知");
        return n;
    }

    public void refresh() {
        try {
            table.setItems(FXCollections.observableArrayList(notificationService.listAll()));
            unreadLabel.setText("未读：" + notificationService.countUnread());
        } catch (Exception e) {
            status("加载通知失败：" + e.getMessage());
        }
    }

    private void status(String m) { if (statusSink != null) statusSink.accept(m); }
    private void showError(String m) {
        new Alert(Alert.AlertType.ERROR, m == null ? "未知错误" : m, ButtonType.OK).showAndWait();
    }
}
