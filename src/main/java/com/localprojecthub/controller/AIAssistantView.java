package com.localprojecthub.controller;

import com.localprojecthub.database.DatabaseManager;
import com.localprojecthub.model.Project;
import com.localprojecthub.service.AIAssistantService;
import com.localprojecthub.service.AICollaborationService;
import com.localprojecthub.service.AISuggestionService;
import com.localprojecthub.service.ProjectService;
import com.localprojecthub.service.ProjectSummaryService;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;

import java.util.function.Consumer;

/**
 * AI 助手中心（阶段六）：按项目组织「AI 建议 / 智能分析 / 项目总结」三个页签。
 */
public class AIAssistantView {

    private final ProjectService projectService;
    private final BorderPane root = new BorderPane();
    private final ComboBox<Project> projectCombo = new ComboBox<>(FXCollections.observableArrayList());
    private final AISuggestionPanel suggestionPanel;
    private final AIAnalysisPanel analysisPanel;
    private final ProjectSummaryPanel summaryPanel;

    public AIAssistantView(ProjectService projectService, DatabaseManager db,
                           AIAssistantService assistant, AICollaborationService collaboration,
                           AISuggestionService suggestion, ProjectSummaryService summary,
                           Consumer<String> statusSink) {
        this.projectService = projectService;
        this.suggestionPanel = new AISuggestionPanel(suggestion, statusSink);
        this.analysisPanel = new AIAnalysisPanel(assistant, collaboration, suggestion, statusSink);
        this.summaryPanel = new ProjectSummaryPanel(summary, db, statusSink);
        buildUi();
        refreshProjects();
    }

    public BorderPane getRoot() { return root; }

    private void buildUi() {
        Label title = new Label("AI 助手与智能分析");
        title.setStyle("-fx-font-size:20px;-fx-font-weight:bold;");
        projectCombo.setMaxWidth(280);
        projectCombo.setOnAction(e -> onProjectChanged());
        HBox spacer = new HBox();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox top = new HBox(12, title, spacer, new Label("项目："), projectCombo);
        top.setAlignment(Pos.CENTER_LEFT);
        top.setPadding(new Insets(14, 18, 10, 18));

        TabPane tabs = new TabPane();
        tabs.getTabs().addAll(
                new Tab("AI 建议", suggestionPanel.getRoot()),
                new Tab("智能分析", analysisPanel.getRoot()),
                new Tab("项目总结", summaryPanel.getRoot()));
        root.setTop(top);
        root.setCenter(tabs);
    }

    private void refreshProjects() {
        projectCombo.setItems(FXCollections.observableArrayList(projectService.listAll()));
        if (!projectCombo.getItems().isEmpty()) {
            projectCombo.getSelectionModel().selectFirst();
            onProjectChanged();
        }
    }

    private void onProjectChanged() {
        Project p = projectCombo.getSelectionModel().getSelectedItem();
        if (p == null) return;
        long id = p.getId();
        suggestionPanel.setProject(id);
        analysisPanel.setProject(id);
        summaryPanel.setProject(id);
    }

    /** 供外部（通知中心 AI 建议入口）刷新建议列表。 */
    public void refreshSuggestions() {
        suggestionPanel.refresh();
    }
}
