@echo off
chcp 65001 >nul
setlocal
REM ============================================================
REM Local Project Hub 一键打包脚本（Windows）
REM 产物 1：app-image 目录（自带私有 JRE，解压即用，无需安装 JDK）
REM 产物 2：exe 安装包（需先安装 WiX Toolset 3.x 并加入 PATH，可选）
REM ============================================================

cd /d "%~dp0"
set APP_NAME=Local Project Hub
set VERSION=1.0.0

echo [1/5] 清理旧产物...
if exist release rmdir /s /q release
if exist target\jpackage-input rmdir /s /q target\jpackage-input

echo [2/5] 编译并打包（生成可执行 jar 与依赖 lib）...
call mvn -B clean package -DskipTests
if errorlevel 1 goto :fail

echo [3/5] 准备 jpackage 输入目录...
mkdir target\jpackage-input
copy target\local-project-hub-%VERSION%-SNAPSHOT.jar target\jpackage-input\ >nul
xcopy target\lib target\jpackage-input\lib\ /E /I /Q /Y >nul

echo [4/5] 生成 app-image（免环境运行目录）...
jpackage --type app-image --name "%APP_NAME%" --app-version %VERSION% --vendor LocalProjectHub ^
  --input target\jpackage-input --main-jar local-project-hub-%VERSION%-SNAPSHOT.jar ^
  --dest release --java-options "-Dfile.encoding=UTF-8"
if errorlevel 1 goto :fail

echo [5/5] 尝试生成 exe 安装包（需 WiX Toolset，失败不影响 app-image）...
where candle.exe >nul 2>nul
if errorlevel 1 (
  echo   跳过 exe：未检测到 WiX Toolset。app-image 已可直接使用。
  echo   如需 exe 安装包，请安装 https://wixtoolset.org 后重新运行本脚本。
) else (
  jpackage --type exe --app-image "release\%APP_NAME%" --name "%APP_NAME%" --app-version %VERSION% ^
    --vendor LocalProjectHub --dest release\installer --win-menu --win-shortcut
  if errorlevel 1 echo   exe 生成失败，但 app-image 仍可用。
)

echo.
echo 打包完成！app-image 位置：release\%APP_NAME%\%APP_NAME%.exe
goto :end

:fail
echo 打包失败，请查看上方 Maven / jpackage 输出。
exit /b 1

:end
endlocal
