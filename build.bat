@echo off
echo Building MP3 Processor...

REM Check if Maven is available
where mvn >nul 2>&1
if %errorlevel% == 0 (
    echo Using local Maven installation
    mvn clean package -DskipTests
) else (
    echo Maven not found, trying Maven wrapper
    .\mvnw.cmd clean package -DskipTests
)

if %errorlevel% == 0 (
    echo.
    echo Build successful! 
    echo JAR file created at: target\mp3-processor-0.0.1-SNAPSHOT.jar
    echo.
    echo Usage: java -jar target\mp3-processor-0.0.1-SNAPSHOT.jar ^<input-dir^> ^<output-dir^>
) else (
    echo.
    echo Build failed! Please check the error messages above.
)

pause
