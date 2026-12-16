package com.localprojecthub.controller;

import javafx.fxml.FXML;
import javafx.scene.control.Label;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 主窗口控制器：目前负责基础导航骨架与状态栏展示。
 * 后续阶段将在此接入页面切换与各业务模块。
 */
public class MainController {

    private static final Logger log = LoggerFactory.getLogger(MainController.class);

    @FXML
    private Label statusLabel;

    @FXML
    public void initialize() {
        if (statusLabel != null) {
            statusLabel.setText("就绪 · 数据库连接状态：未初始化");
        }
        log.debug("主窗口控制器初始化完成");
    }
}
