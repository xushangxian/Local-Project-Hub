package com.localprojecthub.controller;

import com.localprojecthub.dao.AppSettingDao;
import com.localprojecthub.database.DatabaseManager;
import com.localprojecthub.service.AIAssistantService;
import com.localprojecthub.service.AICollaborationService;
import com.localprojecthub.service.AISuggestionService;
import com.localprojecthub.service.BackupService;
import com.localprojecthub.service.DashboardService;
import com.localprojecthub.service.SettingsService;
import com.localprojecthub.service.DevelopmentLogService;
import com.localprojecthub.service.MilestoneService;
import com.localprojecthub.service.NotificationService;
import com.localprojecthub.service.ProgressService;
import com.localprojecthub.service.ProjectDirectoryService;
import com.localprojecthub.service.ProjectMaterialService;
import com.localprojecthub.service.ProjectSummaryService;
import com.localprojecthub.service.TaskService;
import com.localprojecthub.service.TechnicalDecisionService;
import com.localprojecthub.service.TimelineService;
import com.localprojecthub.service.ProjectService;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 主窗口控制器：负责导航与内容区视图切换。
 *
 * <p>阶段五接入：首页改为 {@link DashboardView} 仪表盘；「通知中心」接入
 * {@link NotificationPanel}；应用启动时检查一次通知并每 30 分钟后台检查
 * （检查在后台线程执行，不阻塞 JavaFX UI 线程，FR-NOTICE-006）。</p>
 */
public class MainController {

    private static final Logger log = LoggerFactory.getLogger(MainController.class);

    @FXML
    private Label statusLabel;
    @FXML
    private StackPane contentStack;
    @FXML
    private VBox homePane;
    @FXML
    private Button notificationBtn;

    private ProjectService projectService;
    private ProjectDirectoryService dirService;
    private TaskService taskService;
    private MilestoneService milestoneService;
    private ProgressService progressService;
    private DevelopmentLogService logService;
    private TimelineService timelineService;
    private TechnicalDecisionService decisionService;
    private ProjectMaterialService materialService;
    private DashboardService dashboardService;
    private NotificationService notificationService;
    private AIAssistantService aiAssistantService;
    private AICollaborationService aiCollaborationService;
    private AISuggestionService aiSuggestionService;
    private ProjectSummaryService projectSummaryService;
    private BackupService backupService;
    private SettingsService settingsService;
    private AppSettingDao settingDao;

    private WorkTrackingView workTracking;
    private DevelopmentView developmentView;
    private DashboardView dashboardView;
    private NotificationPanel notificationPanel;
    private AIAssistantView aiAssistantView;
    private BackupView backupView;
    private SettingsView settingsView;
    private Node homeView;
    private ProjectListView projectList;
    private Timeline notificationTimeline;

    @FXML
    public void initialize() {
        DatabaseManager db = DatabaseManager.getInstance();
        this.projectService = new ProjectService(db);
        this.dirService = new ProjectDirectoryService(db);
        this.taskService = new TaskService(db);
        this.milestoneService = new MilestoneService(db);
        this.progressService = new ProgressService(db);
        this.logService = new DevelopmentLogService(db);
        this.timelineService = new TimelineService(db);
        this.decisionService = new TechnicalDecisionService(db);
        this.materialService = new ProjectMaterialService(db);
        this.dashboardService = new DashboardService(db);
        this.notificationService = new NotificationService(db);
        this.settingDao = new AppSettingDao(db);
        // 阶段六：AI 助手服务
        this.aiAssistantService = new AIAssistantService(db, settingDao,
                new com.localprojecthub.ai.WindowsCredentialApiKeyStore());
        this.aiCollaborationService = new AICollaborationService(db);
        this.aiSuggestionService = new AISuggestionService(db);
        this.projectSummaryService = new ProjectSummaryService(db);
        // 阶段七：备份恢复与系统设置
        this.backupService = new BackupService(db);
        this.settingsService = new SettingsService(db);

        // 阶段五：首页改为仪表盘，替换原欢迎占位
        this.dashboardView = new DashboardView(dashboardService, projectService, this::setStatus);
        this.homeView = dashboardView.getRoot();
        this.dashboardView.refresh();

        startNotificationScheduler();
        runAutoBackupCheckAsync();
        setStatus("就绪 · 首页、通知、AI 助手与备份已就绪");
        log.debug("主窗口控制器初始化完成（阶段七）");
    }

    @FXML
    private void onHome() {
        show(homeView);
        if (dashboardView != null) {
            dashboardView.refresh();
        }
        setStatus("首页");
    }

    @FXML
    private void onProjects() {
        if (projectList == null) {
            projectList = new ProjectListView(projectService, dirService, settingDao,
                    this::showDetail, this::setStatus);
        } else {
            projectList.refreshPublic();
        }
        show(projectList.getRoot());
    }

    @FXML
    private void onTasks() {
        if (workTracking == null) {
            workTracking = new WorkTrackingView(projectService, taskService, milestoneService, progressService, this::setStatus);
        }
        show(workTracking.getRoot());
        setStatus("任务中心");
    }

    @FXML
    private void onDevelopment() {
        if (developmentView == null) {
            developmentView = new DevelopmentView(projectService, taskService, logService,
                    timelineService, decisionService, materialService, this::setStatus);
        }
        show(developmentView.getRoot());
        setStatus("开发记录中心");
    }

    @FXML
    private void onNotifications() {
        if (notificationPanel == null) {
            notificationPanel = new NotificationPanel(notificationService, this::setStatus);
        } else {
            notificationPanel.refresh();
        }
        show(notificationPanel.getRoot());
        setStatus("通知中心");
    }

    @FXML
    private void onAI() {
        if (aiAssistantView == null) {
            aiAssistantView = new AIAssistantView(projectService, DatabaseManager.getInstance(),
                    aiAssistantService, aiCollaborationService, aiSuggestionService,
                    projectSummaryService, this::setStatus);
        } else {
            aiAssistantView.refreshSuggestions();
        }
        show(aiAssistantView.getRoot());
        setStatus("AI 助手与智能分析");
    }

    @FXML
    private void onBackup() {
        if (backupView == null) {
            backupView = new BackupView(backupService, this::setStatus);
        } else {
            backupView.refresh();
        }
        show(backupView.getRoot());
        setStatus("备份管理");
    }

    @FXML
    private void onSettings() {
        if (settingsView == null) {
            settingsView = new SettingsView(settingsService, this::setStatus);
        } else {
            settingsView.refresh();
        }
        show(settingsView.getRoot());
        setStatus("系统设置");
    }

    /** 应用启动时后台检查自动备份（受设置开关控制，不阻塞 UI，FR-BACKUP-001/006）。 */
    private void runAutoBackupCheckAsync() {
        if (!settingsService.isAutoBackupEnabled()) {
            log.debug("自动备份已关闭，跳过启动检查");
            return;
        }
        Thread worker = new Thread(() -> {
            try {
                BackupService.BackupResult r = backupService.checkAutoBackupOnStartup();
                Platform.runLater(() -> {
                    if (r.created) {
                        setStatus("已创建今日自动备份: " + r.info.getFileName());
                        log.info("启动自动备份完成: {}", r.info.getFileName());
                    }
                });
            } catch (Exception e) {
                log.warn("自动备份检查失败: {}", e.getMessage());
                Platform.runLater(() -> setStatus("自动备份失败：" + e.getMessage()));
            }
        }, "auto-backup");
        worker.setDaemon(true);
        worker.start();
    }

    private void showDetail(ProjectDetailView detail) {
        show(detail.getRoot());
    }

    /** 应用启动检查一次 + 每 30 分钟检查一次（后台线程，不阻塞 UI 线程）。 */
    private void startNotificationScheduler() {
        // 启动后延迟 2 秒执行首次检查，避免阻塞窗口显示
        notificationTimeline = new Timeline(
                new KeyFrame(Duration.seconds(2), e -> runNotificationCheckAsync()),
                new KeyFrame(Duration.minutes(NotificationService.CHECK_INTERVAL_MINUTES),
                        e -> runNotificationCheckAsync()));
        notificationTimeline.setCycleCount(Timeline.INDEFINITE);
        notificationTimeline.play();
    }

    private void runNotificationCheckAsync() {
        Thread worker = new Thread(() -> {
            NotificationService.CheckResult result = notificationService.checkAndGenerate();
            Platform.runLater(() -> {
                if (!result.failed) {
                    log.debug("通知检查完成：新增 {}，清理 {}", result.created, result.removed);
                }
                refreshUnreadBadge();
                if (notificationPanel != null) {
                    notificationPanel.refresh();
                }
            });
        }, "notification-check");
        worker.setDaemon(true);
        worker.start();
    }

    private void refreshUnreadBadge() {
        if (notificationBtn == null) {
            return;
        }
        try {
            long unread = notificationService.countUnread();
            notificationBtn.setText(unread > 0 ? "通知中心 (" + unread + ")" : "通知中心");
        } catch (Exception e) {
            log.debug("刷新未读通知角标失败: {}", e.getMessage());
        }
    }

    private void show(Node node) {
        if (contentStack == null || node == null) {
            return;
        }
        if (!contentStack.getChildren().contains(node)) {
            contentStack.getChildren().add(node);
        }
        for (Node child : contentStack.getChildren()) {
            child.setVisible(child == node);
            child.setManaged(child == node);
        }
    }

    private void setStatus(String msg) {
        if (statusLabel != null) {
            statusLabel.setText(msg);
        }
    }
}
