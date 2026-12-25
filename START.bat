@echo off
cd /d "%~dp0"
where java >nul 2>nul
if errorlevel 1 (
  echo Java JDK 17 or newer is required.
  pause
  exit /b 1
)
echo Starting LibraryDesk...
echo Open http://localhost:8080 in your browser.
java CatalogDesk.java --desktop
pause
