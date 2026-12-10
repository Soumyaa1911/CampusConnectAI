@echo off
setlocal
cd /d "%~dp0"
if not exist ".env" (
  echo First copy .env.example to .env and replace the placeholder values.
  echo See README.md for step-by-step instructions.
  pause
  exit /b 1
)
for /f "usebackq eol=# tokens=1,* delims==" %%A in (".env") do set "%%A=%%B"
if "%JWT_SECRET%"=="REPLACE_WITH_RANDOM_32_OR_MORE_CHARACTERS" (
  echo Set JWT_SECRET in .env before starting.
  pause
  exit /b 1
)
if "%ADMIN_PASSWORD%"=="REPLACE_WITH_STRONG_PASSWORD" (
  echo Set ADMIN_PASSWORD in .env before starting.
  pause
  exit /b 1
)
if "%DB_PASSWORD%"=="REPLACE_WITH_MYSQL_PASSWORD" (
  echo Set DB_PASSWORD in .env before starting.
  pause
  exit /b 1
)
where java >nul 2>&1 || (echo Install Java 17 or newer LTS and set JAVA_HOME/PATH. & pause & exit /b 1)
where node >nul 2>&1 || (echo Install Node.js LTS. & pause & exit /b 1)
start "CampusConnectAI Backend" /D "%~dp0backend" cmd /k "call mvnw.cmd spring-boot:run"
start "CampusConnectAI Frontend" /D "%~dp0frontend" cmd /k "npm ci --no-audit --no-fund && npm run dev"
echo Started both terminal windows. Wait for Spring Boot and Vite.
echo Open http://localhost:5173 in your browser.
pause
