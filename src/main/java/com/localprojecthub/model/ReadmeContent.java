package com.localprojecthub.model;

/**
 * README 读取结果（功能结构文档 3.2.4）。
 *
 * <p>区分三种情况：存在并成功读取、文件不存在（空状态）、读取失败（错误提示）。
 * 界面据此展示内容或合理提示，而不是抛异常中断。</p>
 */
public class ReadmeContent {

    public enum State {
        FOUND,      // 存在且读取成功
        NOT_FOUND,  // 不存在（空状态）
        ERROR       // 存在但读取失败
    }

    private final State state;
    private final String content;
    private final String message;
    private final String filePath;

    private ReadmeContent(State state, String content, String message, String filePath) {
        this.state = state;
        this.content = content;
        this.message = message;
        this.filePath = filePath;
    }

    public static ReadmeContent found(String content, String filePath) {
        return new ReadmeContent(State.FOUND, content, null, filePath);
    }

    public static ReadmeContent notFound(String filePath) {
        return new ReadmeContent(State.NOT_FOUND, null, "主目录下未找到 README.md", filePath);
    }

    public static ReadmeContent error(String message, String filePath) {
        return new ReadmeContent(State.ERROR, null, message, filePath);
    }

    public boolean isFound() {
        return state == State.FOUND;
    }

    public State getState() {
        return state;
    }

    public String getContent() {
        return content;
    }

    public String getMessage() {
        return message;
    }

    public String getFilePath() {
        return filePath;
    }
}
