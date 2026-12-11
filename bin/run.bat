@echo off
echo.
echo [信息] 使用Jar命令运行Web工程。
echo.

cd %~dp0
cd ../ruoyi-admin/target

set JAVA_OPTS=-Xms256m -Xmx1024m -XX:MetaspaceSize=128m -XX:MaxMetaspaceSize=512m

rem runtime profile: dev (default) or prod, override with the PROFILE env var
if "%PROFILE%"=="" set PROFILE=dev
java -jar %JAVA_OPTS% -Dspring.profiles.active=%PROFILE% ruoyi-admin.jar

cd bin
pause