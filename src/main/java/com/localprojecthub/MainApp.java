package com.localprojecthub;

import com.localprojecthub.database.DatabaseManager;
import com.localprojecthub.exception.DatabaseException;
import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.stage.Stage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URL;

/**
 * Local Project Hub 应用主入口。
 *
 * 启动时完成数据库初始化（首次自动建库、已存在则按需迁移），再加载主窗口。
 */
public class MainApp extends Application {

    private static final Logger log = LoggerFactory.getLogger(MainApp.class);

    public static final String APP_NAME = "Local Project Hub";
    public static final String APP_VERSION = "1.0.0-SNAPSHOT";

    @Override
    public void start(Stage primaryStage) throws IOException {
        // 第一阶段：启动即初始化数据库（首次自动建库 + 默认数据 + 版本迁移）
        try {
            DatabaseManager.getInstance().initialize();
            log.info("数据库初始化成功: {}", DatabaseManager.getInstance().getDatabasePath());
        } catch (DatabaseException e) {
            log.error("数据库初始化失败", e);
            new Alert(Alert.AlertType.ERROR,
                    "数据库初始化失败，应用无法启动：\n" + e.getMessage()).showAndWait();
            return;
        }

        URL fxmlUrl = getClass().getResource("/fxml/MainView.fxml");
        if (fxmlUrl == null) {
            throw new IOException("无法加载主窗口布局：/fxml/MainView.fxml");
        }

        FXMLLoader loader = new FXMLLoader(fxmlUrl);
        Scene scene = new Scene(loader.load(), 1280, 720);

        URL cssUrl = getClass().getResource("/css/main.css");
        if (cssUrl != null) {
            scene.getStylesheets().add(cssUrl.toExternalForm());
        }

        primaryStage.setTitle(APP_NAME + "  v" + APP_VERSION);
        primaryStage.setScene(scene);
        primaryStage.setMinWidth(1024);
        primaryStage.setMinHeight(640);
        primaryStage.show();

        log.info("{} 启动完成", APP_NAME);
    }

    public static void main(String[] args) {
        log.info("正在启动 {} v{}", APP_NAME, APP_VERSION);
        launch(args);
    }
}
