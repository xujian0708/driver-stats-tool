@echo off
setlocal
rem ============================================================
rem  Driver Stats Tool - one-click start script (Windows)
rem
rem  Usage:
rem    start.bat        Connect to MySQL. Put the MySQL account in
rem                    config\application.yml first (see README.md).
rem    start.bat h2     Use the embedded H2 database instead. No MySQL
rem                    needed; data is stored in the .\data folder.
rem
rem  The browser page is available at http://localhost:8080 after startup.
rem ============================================================
cd /d "%~dp0"

where java >nul 2>nul
if errorlevel 1 (
    echo [ERROR] Java was not found. Please install JDK 17 or later.
    pause
    exit /b 1
)

set "JAR=target\driver-stats-tool-1.0.0.jar"
if not exist "%JAR%" (
    echo Building the project, please wait...
    call mvnw.cmd -q -DskipTests package
    if errorlevel 1 (
        echo [ERROR] Build failed. Run "mvnw.cmd test" to see the details.
        pause
        exit /b 1
    )
)

echo Starting Driver Stats Tool. Open http://localhost:8080 in your browser.
echo Press Ctrl+C to stop.
if "%~1"=="h2" (
    java -jar "%JAR%" --spring.datasource.url=jdbc:h2:file:./data/driver-stats --spring.datasource.driver-class-name=org.h2.Driver --spring.datasource.username=sa --spring.datasource.password=
) else (
    java -jar "%JAR%"
)

echo.
echo The application has stopped.
pause
