package com.localprojecthub.controller;

import com.localprojecthub.model.Project;
import com.localprojecthub.model.ProjectDirectory;
import com.localprojecthub.model.ProjectType;
import com.localprojecthub.model.ReadmeContent;
import com.localprojecthub.model.TechStack;
import com.localprojecthub.model.enums.ProgressMode;
import com.localprojecthub.model.enums.ProjectStatus;
import com.localprojecthub.model.enums.UsageType;
import com.localprojecthub.service.ProjectDirectoryService;
import com.localprojecthub.service.ProjectService;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.Separator;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.function.Consumer;

/**
 * 项目详情 / 编辑视图（阶段二，功能结构文档 3.2.1~3.2.4）。
 *
 * <p>纯 Java 代码构建，覆盖：项目基本信息、性质分类、技术栈多选、
 * 日期与状态管理、目录增删改/设主目录/有效性检查/打开、README 展示。
 * 所有写操作通过 Service 层，业务规则不在此视图重复实现。</p>
 */
public class ProjectDetailView {

    private static final Logger log = LoggerFactory.getLogger(ProjectDetailView.class);
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ISO_LOCAL_DATE;

    private final ProjectService projectService;
    private final ProjectDirectoryService dirService;
    private final long projectId; // 0 表示新建
    private final Runnable onBack;
    private final Consumer<String> statusSink;

    private final BorderPane root = new BorderPane();

    private TextField nameField;
    private TextArea descArea;
    private ComboBox<ProjectType> typeCombo;
    private ComboBox<ProjectStatus> statusCombo;
    private ComboBox<ProgressMode> progressModeCombo;
    private DatePicker startDatePicker;
    private DatePicker expectedDatePicker;
    private DatePicker actualDatePicker;
    private TextField manualProgressField;
    private ListView<TechStack> techStackList;
    private TableView<ProjectDirectory> dirTable;
    private TextArea readmeArea;

    public ProjectDetailView(ProjectService projectService, ProjectDirectoryService dirService,
                             long projectId, Runnable onBack, Consumer<String> statusSink) {
        this.projectService = projectService;
        this.dirService = dirService;
        this.projectId = projectId;
        this.onBack = onBack;
        this.statusSink = statusSink;
        buildUi();
        loadData();
    }

    public BorderPane getRoot() {
        return root;
    }

    private void buildUi() {
        root.setTop(buildHeader());
        SplitPane split = new SplitPane();
        split.setDividerPositions(0.56);
        split.getItems().addAll(buildProjectForm(), buildSidePanel());
        root.setCenter(split);
    }

    private HBox buildHeader() {
        Label title = new Label(projectId == 0 ? "新建项目" : "项目详情 / 编辑");
        title.setStyle("-fx-font-size:18px;-fx-font-weight:bold;");
        Button back = new Button("← 返回列表");
        back.setOnAction(e -> onBack.run());
        HBox spacer = new HBox();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox box = new HBox(12, title, spacer, back);
        box.setAlignment(Pos.CENTER_LEFT);
        box.setPadding(new Insets(14, 18, 14, 18));
        box.setStyle("-fx-background-color:#FFFFFF;-fx-border-color:#E5E7EB;-fx-border-width:0 0 0.5 0;");
        return box;
    }

    private VBox buildProjectForm() {
        nameField = new TextField();
        nameField.setPromptText("项目名称（必填）");
        descArea = new TextArea();
        descArea.setPromptText("项目简介");
        descArea.setPrefRowCount(3);
        descArea.setWrapText(true);

        typeCombo = new ComboBox<>(FXCollections.observableArrayList(projectService.listProjectTypes()));
        typeCombo.setMaxWidth(Double.MAX_VALUE);
        statusCombo = new ComboBox<>(FXCollections.observableArrayList(ProjectStatus.values()));
        progressModeCombo = new ComboBox<>(FXCollections.observableArrayList(ProgressMode.values()));

        startDatePicker = new DatePicker();
        expectedDatePicker = new DatePicker();
        actualDatePicker = new DatePicker();
        manualProgressField = new TextField("0");

        techStackList = new ListView<>(FXCollections.observableArrayList(projectService.listTechStacks()));
        techStackList.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        techStackList.setPrefHeight(120);

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(9);
        grid.setPadding(new Insets(16));
        int r = 0;
        grid.add(label("项目名称 *"), 0, r); grid.add(nameField, 1, r++);
        grid.add(label("项目简介"), 0, r); grid.add(descArea, 1, r++);
        grid.add(label("项目性质"), 0, r); grid.add(typeCombo, 1, r++);
        grid.add(label("项目状态"), 0, r); grid.add(statusCombo, 1, r++);
        grid.add(label("进度模式"), 0, r); grid.add(progressModeCombo, 1, r++);
        grid.add(label("开始日期"), 0, r); grid.add(startDatePicker, 1, r++);
        grid.add(label("预计完成"), 0, r); grid.add(expectedDatePicker, 1, r++);
        grid.add(label("实际完成"), 0, r); grid.add(actualDatePicker, 1, r++);
        grid.add(label("手动进度"), 0, r); grid.add(manualProgressField, 1, r++);
        grid.add(label("技术栈（多选）"), 0, r); grid.add(techStackList, 1, r++);
        GridPane.setHgrow(nameField, Priority.ALWAYS);
        GridPane.setHgrow(descArea, Priority.ALWAYS);
        GridPane.setHgrow(techStackList, Priority.ALWAYS);
        GridPane.setVgrow(techStackList, Priority.ALWAYS);

        Button save = new Button(projectId == 0 ? "创建项目" : "保存修改");
        save.setStyle("-fx-background-color:#2563EB;-fx-text-fill:white;-fx-font-weight:bold;");
        save.setOnAction(e -> onSave());
        HBox actions = new HBox(10, save);
        actions.setPadding(new Insets(0, 16, 16, 16));

        VBox form = new VBox(6, new Label("基本信息"), new Separator(), grid, actions);
        form.setPadding(new Insets(12));
        return form;
    }

    private VBox buildSidePanel() {
        dirTable = new TableView<>();
        dirTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        dirTable.setPlaceholder(new Label("暂无关联目录"));
        dirTable.getColumns().addAll(
                column("名称", "directoryName"),
                column("路径", "directoryPath"),
                column("用途", "usageType"),
                column("状态", "availabilityStatus"),
                column("主", "main")
        );

        Button addBtn = new Button("添加目录");
        addBtn.setOnAction(e -> onAddDirectory());
        Button setMainBtn = new Button("设为主目录");
        setMainBtn.setOnAction(e -> onSetMain());
        Button relocateBtn = new Button("重新关联");
        relocateBtn.setOnAction(e -> onRelocate());
        Button checkBtn = new Button("检查有效性");
        checkBtn.setOnAction(e -> onCheck());
        Button openBtn = new Button("打开目录");
        openBtn.setOnAction(e -> onOpen());
        Button removeBtn = new Button("移除关联");
        removeBtn.setOnAction(e -> onRemove());
        javafx.scene.layout.FlowPane dirButtons = new javafx.scene.layout.FlowPane(6, 6);
        dirButtons.getChildren().addAll(addBtn, setMainBtn, relocateBtn, checkBtn, openBtn, removeBtn);

        readmeArea = new TextArea();
        readmeArea.setEditable(false);
        readmeArea.setWrapText(true);
        readmeArea.setPromptText("主目录 README.md 内容将在此展示");
        VBox.setVgrow(readmeArea, Priority.ALWAYS);

        VBox side = new VBox(8,
                new Label("本地目录"), new Separator(), dirTable, dirButtons,
                new Label("README 介绍"), new Separator(), readmeArea);
        side.setPadding(new Insets(12));
        VBox.setVgrow(dirTable, Priority.SOMETIMES);
        return side;
    }

    private TableColumn<ProjectDirectory, String> column(String title, String property) {
        TableColumn<ProjectDirectory, String> col = new TableColumn<>(title);
        col.setCellValueFactory(new PropertyValueFactory<>(property));
        return col;
    }

    private Label label(String text) {
        Label l = new Label(text);
        l.setAlignment(Pos.CENTER_RIGHT);
        l.setMaxWidth(Double.MAX_VALUE);
        return l;
    }

    private void loadData() {
        if (projectId == 0) {
            statusCombo.setValue(ProjectStatus.NOT_STARTED);
            progressModeCombo.setValue(ProgressMode.AUTO);
            typeCombo.getSelectionModel().selectFirst();
            return;
        }
        Project p = projectService.getById(projectId);
        nameField.setText(p.getProjectName());
        descArea.setText(p.getDescription());
        statusCombo.setValue(p.getStatus());
        progressModeCombo.setValue(p.getProgressMode());
        startDatePicker.setValue(toLocalDate(p.getStartDate()));
        expectedDatePicker.setValue(toLocalDate(p.getExpectedEndDate()));
        actualDatePicker.setValue(toLocalDate(p.getActualEndDate()));
        manualProgressField.setText(String.valueOf(p.getManualProgress()));
        for (int i = 0; i < typeCombo.getItems().size(); i++) {
            ProjectType t = typeCombo.getItems().get(i);
            if (p.getProjectTypeId() != null && p.getProjectTypeId().equals(t.getId())) {
                typeCombo.getSelectionModel().select(i);
                break;
            }
        }

        List<Long> selectedIds = projectService.getTechStacksOf(projectId).stream().map(TechStack::getId).toList();
        for (int i = 0; i < techStackList.getItems().size(); i++) {
            if (selectedIds.contains(techStackList.getItems().get(i).getId())) {
                techStackList.getSelectionModel().select(i);
            }
        }
        refreshDirectories();
        loadReadme();
    }

    private void refreshDirectories() {
        dirTable.setItems(FXCollections.observableArrayList(dirService.listByProject(projectId)));
    }

    private void loadReadme() {
        ReadmeContent readme = dirService.readMainReadme(projectId);
        if (readme.isFound()) {
            readmeArea.setText(readme.getContent());
        } else {
            readmeArea.setText(readme.getMessage() == null ? "" : readme.getMessage());
        }
    }

    private void onSave() {
        try {
            Project p = projectId == 0 ? new Project() : projectService.getById(projectId);
            p.setProjectName(nameField.getText());
            p.setDescription(descArea.getText());
            p.setProjectTypeId(typeCombo.getValue() == null ? null : typeCombo.getValue().getId());
            p.setStatus(statusCombo.getValue());
            p.setProgressMode(progressModeCombo.getValue());
            p.setStartDate(toIso(startDatePicker.getValue()));
            p.setExpectedEndDate(toIso(expectedDatePicker.getValue()));
            if (actualDatePicker.getValue() != null) {
                p.setActualEndDate(toIso(actualDatePicker.getValue()));
            }
            p.setManualProgress(parseDouble(manualProgressField.getText()));
            List<Long> stackIds = techStackList.getSelectionModel().getSelectedItems().stream()
                    .map(TechStack::getId).toList();
            if (projectId == 0) {
                long id = projectService.createWithTechStacks(p, stackIds);
                status("已创建项目: id=" + id);
                showInfo("成功", "项目创建成功");
            } else {
                projectService.updateWithTechStacks(p, stackIds);
                status("已保存项目: " + p.getProjectName());
                showInfo("成功", "修改已保存");
            }
            onBack.run();
        } catch (Exception ex) {
            showError("保存失败", ex.getMessage());
        }
    }

    private ProjectDirectory promptDirectory(ProjectDirectory existing) {
        Dialog<ProjectDirectory> dialog = new Dialog<>();
        dialog.setTitle(existing == null ? "添加目录" : "重新关联目录");
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

        TextField nameF = new TextField(existing == null ? "" : existing.getDirectoryName());
        nameF.setPromptText("目录名称");
        TextField pathF = new TextField(existing == null ? "" : existing.getDirectoryPath());
        pathF.setPromptText("完整路径");
        ComboBox<UsageType> usage = new ComboBox<>(FXCollections.observableArrayList(UsageType.values()));
        usage.setValue(existing == null ? UsageType.SOURCE_CODE : existing.getUsageType());

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(8);
        grid.setPadding(new Insets(14));
        grid.add(new Label("目录名称"), 0, 0); grid.add(nameF, 1, 0);
        grid.add(new Label("完整路径"), 0, 1); grid.add(pathF, 1, 1);
        grid.add(new Label("用途标签"), 0, 2); grid.add(usage, 1, 2);
        dialog.getDialogPane().setContent(grid);
        dialog.setResultConverter(bt -> {
            if (bt == ButtonType.OK) {
                ProjectDirectory d = existing == null ? new ProjectDirectory() : existing;
                d.setProjectId(projectId);
                d.setDirectoryName(nameF.getText().trim());
                d.setDirectoryPath(pathF.getText().trim());
                d.setUsageType(usage.getValue());
                return d;
            }
            return null;
        });
        return dialog.showAndWait().orElse(null);
    }

    private void onAddDirectory() {
        if (projectId == 0) {
            showError("无法添加", "请先创建项目再添加目录");
            return;
        }
        ProjectDirectory input = promptDirectory(null);
        if (input == null) {
            return;
        }
        try {
            dirService.addDirectory(projectId, input.getDirectoryName(), input.getDirectoryPath(), input.getUsageType());
            status("已添加目录");
            refreshDirectories();
        } catch (Exception ex) {
            showError("添加目录失败", ex.getMessage());
        }
    }

    private void onRelocate() {
        ProjectDirectory sel = dirTable.getSelectionModel().getSelectedItem();
        if (sel == null) {
            showError("未选择", "请先选择一个目录");
            return;
        }
        ProjectDirectory input = promptDirectory(sel);
        if (input == null) {
            return;
        }
        try {
            dirService.relocate(sel.getId(), input.getDirectoryName(), input.getDirectoryPath(), input.getUsageType());
            status("已重新关联目录");
            refreshDirectories();
            loadReadme();
        } catch (Exception ex) {
            showError("重新关联失败", ex.getMessage());
        }
    }

    private void onSetMain() {
        ProjectDirectory sel = dirTable.getSelectionModel().getSelectedItem();
        if (sel == null) {
            showError("未选择", "请先选择一个目录");
            return;
        }
        try {
            dirService.setMainDirectory(sel.getId());
            status("已设置主目录: " + sel.getDirectoryName());
            refreshDirectories();
            loadReadme();
        } catch (Exception ex) {
            showError("设置主目录失败", ex.getMessage());
        }
    }

    private void onCheck() {
        if (projectId == 0) {
            return;
        }
        try {
            dirService.checkAllForProject(projectId);
            status("已完成目录有效性检查");
            refreshDirectories();
        } catch (Exception ex) {
            showError("检查失败", ex.getMessage());
        }
    }

    private void onOpen() {
        ProjectDirectory sel = dirTable.getSelectionModel().getSelectedItem();
        if (sel == null) {
            showError("未选择", "请先选择一个目录");
            return;
        }
        try {
            dirService.openInDesktop(sel.getId());
            status("已打开目录: " + sel.getDirectoryName());
        } catch (Exception ex) {
            showError("打开失败", ex.getMessage());
        }
    }

    private void onRemove() {
        ProjectDirectory sel = dirTable.getSelectionModel().getSelectedItem();
        if (sel == null) {
            showError("未选择", "请先选择一个目录");
            return;
        }
        try {
            dirService.removeDirectory(sel.getId());
            status("已移除目录关联（磁盘文件未改动）");
            refreshDirectories();
            loadReadme();
        } catch (Exception ex) {
            showError("移除失败", ex.getMessage());
        }
    }

    private LocalDate toLocalDate(String iso) {
        if (iso == null || iso.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(iso.substring(0, 10), DATE_FMT);
        } catch (Exception e) {
            return null;
        }
    }

    private String toIso(LocalDate date) {
        return date == null ? null : date.format(DATE_FMT);
    }

    private double parseDouble(String text) {
        try {
            double v = Double.parseDouble(text == null ? "0" : text.trim());
            return (v < 0 || v > 100) ? 0 : v;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private void status(String msg) {
        if (statusSink != null) {
            statusSink.accept(msg);
        }
        log.debug(msg);
    }

    private void showInfo(String title, String msg) {
        new Alert(Alert.AlertType.INFORMATION, msg, ButtonType.OK).showAndWait();
    }

    private void showError(String title, String msg) {
        new Alert(Alert.AlertType.ERROR, msg == null ? "未知错误" : msg, ButtonType.OK).showAndWait();
    }
}
