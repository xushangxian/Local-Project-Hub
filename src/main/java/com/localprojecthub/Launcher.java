package com.localprojecthub;

/**
 * 独立启动器，供 jpackage 打包时作为入口使用（第零步预留）。
 * 将 JavaFX Application 的启动与最终打包入口解耦，便于后续调整。
 */
public class Launcher {

    public static void main(String[] args) {
        MainApp.main(args);
    }
}
