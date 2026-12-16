package com.localprojecthub.controller;

import com.localprojecthub.model.TimelineEvent;
import com.localprojecthub.service.TimelineService;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;

import java.util.List;
import java.util.function.Consumer;

/**
 * 项目时间线面板（阶段四）：按时间倒序展示由业务记录派生的事件。
 */
public class TimelinePanel {

    private final TimelineService timelineService;
    private final Consumer<String> statusSink;
    private final BorderPane root = new BorderPane();
    private TableView<TimelineEvent> table;
    private long projectId;

    public TimelinePanel(TimelineService timelineService, Consumer<String> statusSink) {
        this.timelineService = timelineService;
        this.statusSink = statusSink;
        buildUi();
    }

    public BorderPane getRoot() { return root; }

    public void setProject(long projectId) {
        this.projectId = projectId;
        refresh();
    }

    private void buildUi() {
        Button refreshBtn = new Button("刷新时间线");
        refreshBtn.setOnAction(e -> { refresh(); if (statusSink != null) statusSink.accept("时间线已刷新"); });
        FlowPane bar = new FlowPane(6, 6, refreshBtn);
        bar.setPadding(new Insets(8));

        table = new TableView<>();
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        table.setPlaceholder(new Label("该项目暂无时间线事件"));
        table.getColumns().addAll(
                col("时间", "eventTime", 140),
                col("事件类型", "source", 100),
                col("标题", "title", 200),
                col("详情", "detail", 300)
        );
        root.setTop(bar);
        root.setCenter(table);
    }

    @SuppressWarnings("unchecked")
    private TableColumn<TimelineEvent, ?> col(String title, String prop, int w) {
        TableColumn<TimelineEvent, Object> c = new TableColumn<>(title);
        c.setCellValueFactory(new PropertyValueFactory<>(prop));
        c.setPrefWidth(w);
        return c;
    }

    private void refresh() {
        if (projectId > 0) {
            List<TimelineEvent> events = timelineService.build(projectId);
            table.setItems(FXCollections.observableArrayList(events));
        } else {
            table.setItems(FXCollections.observableArrayList());
        }
    }
}
