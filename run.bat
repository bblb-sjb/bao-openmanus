@echo off
echo ========================================
echo   OpenManus Java Edition - 快速启动
echo ========================================
echo.

REM 检查 Java 版本
java -version >nul 2>&1
if %errorlevel% neq 0 (
    echo [错误] 未找到 Java，请先安装 JDK 21+
    pause
    exit /b 1
)

echo [信息] 正在启动 OpenManus...
echo [提示] 请确保已配置 application.yml 中的 API Key
echo [提示] 输入 'exit' 或 'quit' 退出程序
echo.

REM 运行项目
mvn spring-boot:run

pause

