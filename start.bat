@echo off
chcp 65001 >nul
cd /d %~dp0
if not exist "target\mes-scheduler-1.0.0.jar" (
    echo [错误] 未找到 target\mes-scheduler-1.0.0.jar，请先执行 mvn package
    pause
    exit /b 1
)
echo 正在启动 MES 排产服务，日志追加写入 run.log ...
echo 启动后可用 Postman 调用：POST http://localhost:8080/api/sched/task
java -Dfile.encoding=UTF-8 -jar "target\mes-scheduler-1.0.0.jar" >> run.log 2>&1
pause
