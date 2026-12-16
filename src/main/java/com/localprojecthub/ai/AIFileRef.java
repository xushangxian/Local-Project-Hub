package com.localprojecthub.ai;

/**
 * 用户主动选择的单个资料文件引用（阶段六任务 13、SRS FR-AI-006）。
 *
 * <p>只保存路径与元信息，在线发送前用于展示「具体文件信息」。系统不自动遍历目录、
 * 不批量读取、不扫描磁盘；由用户显式选择单个文件（TXT/MD/PDF/DOCX，建议≤10MB）。</p>
 */
public class AIFileRef {

    private String path;
    private String fileName;
    private String extension;
    private long sizeBytes;
    private String content;   // 解析出的文本（TXT/MD 直接读；PDF/DOCX 尽力提取）

    public AIFileRef() {
    }

    public AIFileRef(String path, String fileName, String extension, long sizeBytes, String content) {
        this.path = path;
        this.fileName = fileName;
        this.extension = extension;
        this.sizeBytes = sizeBytes;
        this.content = content;
    }

    public String getPath() { return path; }
    public void setPath(String path) { this.path = path; }
    public String getFileName() { return fileName; }
    public void setFileName(String fileName) { this.fileName = fileName; }
    public String getExtension() { return extension; }
    public void setExtension(String extension) { this.extension = extension; }
    public long getSizeBytes() { return sizeBytes; }
    public void setSizeBytes(long sizeBytes) { this.sizeBytes = sizeBytes; }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }

    /** 人类可读的文件信息，用于发送前展示。 */
    public String describe() {
        return fileName + " (" + extension + ", " + sizeBytes + " 字节)";
    }
}
