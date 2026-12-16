package com.localprojecthub;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.stage.Stage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URL;

/**
 * Local Project Hub 应用主入口。
 *
 * 第零步：建立可运行的 JavaFX 桌面应用骨架，加载主窗口 FXML 与全局样式。
 * 后续阶段将在此接入导航、数据库初始化与业务模块。
 */
public class MainApp extends Application {

    private static final Logger log = LoggerFactory.getLogger(MainApp.class);

    public static final String APP_NAME = "Local Project Hub";
    public static final String APP_VERSION = "1.0.0-SNAPSHOT";

    @Override
    public void start(Stage primaryStage) throws IOException {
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
