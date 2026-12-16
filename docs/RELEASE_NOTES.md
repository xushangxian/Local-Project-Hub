# Local Project Hub 发布说明

## v1.0.0（首个正式版本）

**发布日期**：2026-12-16
**目标平台**：Windows 桌面端（64 位）
**版本性质**：第一版可用发布，覆盖项目管理完整闭环。

### 一、版本亮点

从空工程到完整可交付应用，历经八个阶段建设：

1. **项目档案管理**：项目全生命周期、主目录（只记录不扫描）、技术栈、README 三态、卡片/表格双视图、搜索筛选排序。
2. **任务与进度**：任务增删改与状态流转、里程碑关联与手动确认完成、有效任务等权自动进度（排除取消/删除）。
3. **开发记录**：开发日志（历史版本、逻辑删除可恢复）、聚合式时间线、技术决策、外部资料引用。
4. **首页与通知**：多维度统计看板、待办与近期截止、应用内四类通知（去重、30 分钟检查、不阻塞 UI）。
5. **AI 助手**：手动粘贴 + 在线 API + 本地规则三模式；API Key 存 Windows 凭据保险库；AI 输出一律候选、必须确认；建议三态与转任务二次确认。
6. **备份与恢复**：ZIP 容器 + SHA-256 校验、每日自动备份、保留策略、恢复前安全备份 + 原子替换、版本兼容保护。
7. **系统设置**：自动备份、默认视图、AI 偏好、API Key 状态、数据目录。
8. **打包发布**：jpackage app-image（内置私有 JRE），免环境独立运行。

### 二、安装与运行

- **免环境运行（推荐）**：解压 `release/Local Project Hub/`，运行其中 `Local Project Hub.exe`。无需 JDK/Maven。
- **exe 安装包（可选）**：需 WiX Toolset 环境下执行 `build-release.cmd` 生成。
- **源码运行**：JDK 21 + Maven，`mvn javafx:run`。
- 详细操作见 `docs/用户使用说明.md`。

### 三、数据表与架构

- 20 张数据表、WAL 模式、事务化写入、user_version 版本管理、备份恢复原语。
- 分层架构：Controller / Service / DAO / Database / Model / AI / Exception / Config。
- 数据目录：`%APPDATA%\Local Project Hub\`，与程序目录分离。

### 四、测试与质量

- 自动化测试 **103 项全部通过**（详见 `docs/系统测试报告.md`）。
- 真实启动（javafx:run / java -jar / app-image exe）均验证成功。
- 本版修复 Windows 凭据保险库脚本缺陷，避免 AI API Key 功能报错。

### 五、已知限制

- exe/msi 安装包需 WiX（app-image 不受影响）。
- PDF/DOCX 文本提取未内置（界面明确提示）。
- 通知仅应用内，关闭应用后不后台推送（符合 SRS 设计）。
- 备份文件不加密，请妥善保管；恢复为整体替换，不支持部分恢复。

### 六、后续规划（非本版范围）

- 引入 PDFBox/POI 增强资料解析。
- 增加 exe/msi 一键安装包产物。
- 按需扩展 AI 服务商与提示词模板。

---

**校验信息**
- 主 jar：`target/local-project-hub-1.0.0-SNAPSHOT.jar`
- app-image：`release/Local Project Hub/Local Project Hub.exe`
- 打包脚本：`build-release.cmd`
