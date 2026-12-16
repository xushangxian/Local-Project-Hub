# Local Project Hub

Windows 桌面端个人项目管理软件。以项目档案为中心，统一管理分散的本地项目目录、任务进度、开发日志、技术决策、AI 协作、资料引用与项目总结。

## 技术栈（第一版基线）

- Java 21 LTS + JavaFX 21（FXML + Controller + CSS）
- Maven 3.9+
- SQLite（sqlite-jdbc）
- Jackson / SLF4J + Logback / JUnit 5
- 打包：jpackage

## 环境要求

- JDK 21（`JAVA_HOME` 指向 JDK 根目录）
- Maven 3.9+（`MAVEN_HOME` 指向 Maven 根目录）

已配置阿里云 Maven 镜像：`~/.m2/settings.xml`。

## 常用命令

```bash
# 编译
mvn clean compile

# 运行应用
mvn javafx:run

# 运行测试
mvn test

# 打包（生成可执行 jar + 依赖 lib）
mvn clean package

# 一键打包 app-image / exe（Windows 批处理，见下）
build-release.cmd
```

## 免环境运行（发布包）

执行 `build-release.cmd` 后在 `release/Local Project Hub/` 生成 app-image，内置私有 JRE，
双击 `Local Project Hub.exe` 即可运行，无需安装 JDK。exe 安装包可选（需 WiX Toolset）。

## 交付文档

- `docs/用户使用说明.md`：安装与各功能操作
- `docs/系统测试报告.md`：103 项测试结果与验收对照
- `docs/RELEASE_NOTES.md`：第一版发布说明

## 工程结构

```
src/main/java/com/localprojecthub/
├── MainApp.java          # 应用入口
├── Launcher.java         # jpackage 打包入口（预留）
├── controller/           # JavaFX 控制器
├── model/                # 业务实体
├── dao/                  # 数据访问层
├── service/              # 业务逻辑层
├── ai/                   # AI 服务适配
├── database/             # 数据库管理/迁移
├── filesystem/           # 本地目录与文件
├── backup/               # 备份与恢复
├── util/                 # 通用工具
├── config/               # 应用配置
└── exception/            # 统一异常体系
src/main/resources/
├── fxml/                 # 页面布局
├── css/                  # 界面样式
└── logback.xml           # 日志配置
```

## 开发进度

详见工作区根目录 `开发日志.md`。
