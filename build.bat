@echo off
setlocal
cd /d "%~dp0"

where java >nul 2>nul
if errorlevel 1 (
  echo [ERROR] Java is not installed or not in PATH.
  pause
  exit /b 1
)

java -version 2>&1 | findstr /C:"25" >nul
if errorlevel 1 (
  echo [WARNING] The project targets Java 25. Make sure JAVA_HOME points to JDK 25.
)

if not exist gradlew.bat (
  where gradle >nul 2>nul
  if errorlevel 1 (
    echo [ERROR] Gradle is not installed and Gradle Wrapper is missing.
    echo Install Gradle 9.5.1 or create the wrapper with:
    echo   gradle wrapper --gradle-version 9.5.1
    pause
    exit /b 1
  )
  gradle wrapper --gradle-version 9.5.1
  if errorlevel 1 exit /b 1
)

call gradlew.bat build --stacktrace
if errorlevel 1 (
  echo [ERROR] Build failed. See the error output above.
  pause
  exit /b 1
)

echo.
echo [SUCCESS] Built JAR: build\libs\MC_unnAllinOneMode_hackk.jar
pause
