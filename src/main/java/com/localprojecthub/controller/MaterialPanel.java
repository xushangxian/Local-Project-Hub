package com.localprojecthub.controller;

import com.localprojecthub.model.ProjectMaterial;
import com.localprojecthub.model.enums.AvailabilityStatus;
import com.localprojecthub.model.enums.MaterialType;
import com.localprojecthub.service.ProjectMaterialService;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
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
 * 项目资料面板（阶段四）：资料 CRUD、路径校验、调用系统默认程序打开、删除不删原件。
 */
public class MaterialPanel {

    private final ProjectMaterialService materialService;
    private final Consumer<String> statusSink;
    private final BorderPane root = new BorderPane();

    private TableView<ProjectMaterial> table;
    private long projectId;

    public MaterialPanel(ProjectMaterialService materialService, Consumer<String> statusSink) {
        this.materialService = materialService;
        this.statusSink = statusSink;
        buildUi();
    }

    public BorderPane getRoot() { return root; }

    public void setProject(long projectId) {
        this.projectId = projectId;
        refresh();
    }

    private void buildUi() {
        Button addBtn = new Button("添加资料");
        addBtn.setOnAction(e -> promptMaterial(null));
        Button editBtn = new Button("编辑");
        editBtn.setOnAction(e -> { ProjectMaterial m = sel(); if (m != null) promptMaterial(m); });
        Button openBtn = new Button("打开资料");
        openBtn.setOnAction(e -> {
            ProjectMaterial m = sel();
            if (m == null) return;
            try { materialService.open(m.getId()); status("已请求打开：" + m.getMaterialName()); }
            catch (Exception ex) { showError(ex.getMessage()); refresh(); }
        });
        Button checkBtn = new Button("校验路径");
        checkBtn.setOnAction(e -> {
            if (projectId <= 0) return;
            try { materialService.checkAllPaths(projectId); status("路径校验完成"); refresh(); }
            catch (Exception ex) { showError(ex.getMessage()); }
        });
        Button deleteBtn = new Button("删除记录");
        deleteBtn.setOnAction(e -> {
            ProjectMaterial m = sel();
            if (m == null) return;
            Optional<ButtonType> c = new Alert(Alert.AlertType.CONFIRMATION,
                    "确定删除资料记录 [" + m.getMaterialName() + "]？\n注意：仅删除记录，不会删除原始文件。",
                    ButtonType.OK, ButtonType.CANCEL).showAndWait();
            if (c.isPresent() && c.get() == ButtonType.OK) {
                try { materialService.delete(m.getId()); status("资料记录已删除（原文件保留）"); refresh(); }
                catch (Exception ex) { showError(ex.getMessage()); }
            }
        });
        FlowPane bar = new FlowPane(6, 6, addBtn, editBtn, openBtn, checkBtn, deleteBtn);
        bar.setPadding(new Insets(8));

        table = new TableView<>();
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        table.setPlaceholder(new Label("该项目暂无资料记录"));
        table.getColumns().addAll(
                col("资料名称", "materialName", 150),
                col("类型", "materialType", 80),
                col("路径", "materialPath", 260),
                col("可用性", "availabilityStatus", 90),
                col("说明", "description", 180)
        );
        root.setTop(bar);
        root.setCenter(table);
    }

    @SuppressWarnings("unchecked")
    private TableColumn<ProjectMaterial, ?> col(String title, String prop, int w) {
        TableColumn<ProjectMaterial, Object> c = new TableColumn<>(title);
        c.setCellValueFactory(new PropertyValueFactory<>(prop));
        c.setPrefWidth(w);
        return c;
    }

    private ProjectMaterial sel() {
        ProjectMaterial m = table.getSelectionModel().getSelectedItem();
        if (m == null) showError("请先选择一条资料");
        return m;
    }

    private void refresh() {
        if (projectId > 0) {
            table.setItems(FXCollections.observableArrayList(materialService.listByProject(projectId)));
        }
    }

    private void promptMaterial(ProjectMaterial existing) {
        if (projectId <= 0) { showError("请先选择一个项目"); return; }
        Dialog<ProjectMaterial> dialog = new Dialog<>();
        dialog.setTitle(existing == null ? "添加资料" : "编辑资料");
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

        TextField name = new TextField(nvl(existing == null ? null : existing.getMaterialName()));
        TextField path = new TextField(nvl(existing == null ? null : existing.getMaterialPath()));
        ComboBox<MaterialType> typeBox = new ComboBox<>(FXCollections.observableArrayList(MaterialType.values()));
        typeBox.setValue(existing == null ? MaterialType.OTHER : existing.getMaterialType());
        TextArea desc = new TextArea(nvl(existing == null ? null : existing.getDescription()));
        desc.setPrefRowCount(3);

        GridPane grid = new GridPane();
        grid.setHgap(10); grid.setVgap(8); grid.setPadding(new Insets(12));
        grid.add(new Label("资料名称"), 0, 0); grid.add(name, 1, 0);
        grid.add(new Label("文件路径"), 0, 1); grid.add(path, 1, 1);
        grid.add(new Label("资料类型"), 0, 2); grid.add(typeBox, 1, 2);
        grid.add(new Label("用途说明"), 0, 3); grid.add(desc, 1, 3);
        dialog.getDialogPane().setContent(grid);

        dialog.setResultConverter(bt -> {
            if (bt == ButtonType.OK) {
                ProjectMaterial m = existing == null ? new ProjectMaterial() : existing;
                m.setProjectId(projectId);
                m.setMaterialName(name.getText().trim());
                m.setMaterialPath(path.getText().trim());
                m.setMaterialType(typeBox.getValue());
                m.setDescription(desc.getText());
                if (m.getAvailabilityStatus() == null) {
                    m.setAvailabilityStatus(AvailabilityStatus.UNKNOWN);
                }
                return m;
            }
            return null;
        });
        ProjectMaterial result = dialog.showAndWait().orElse(null);
        if (result == null) return;
        try {
            if (existing == null) { materialService.create(result); status("资料已添加"); }
            else { materialService.update(result); status("资料已更新"); }
            refresh();
        } catch (Exception ex) {
            showError(ex.getMessage());
        }
    }

    private String nvl(String s) { return s == null ? "" : s; }
    private void status(String m) { if (statusSink != null) statusSink.accept(m); }
    private void showError(String m) {
        new Alert(Alert.AlertType.ERROR, m == null ? "未知错误" : m, ButtonType.OK).showAndWait();
    }
}
