@echo off
cd /d "%~dp0"
powershell -NoProfile -Command "$ws=New-Object -ComObject WScript.Shell; $link=$ws.CreateShortcut((Join-Path ([Environment]::GetFolderPath('Desktop')) 'LibraryDesk.lnk')); $link.TargetPath=(Join-Path (Get-Location) 'START.bat'); $link.WorkingDirectory=(Get-Location).Path; $link.Description='Open LibraryDesk'; $link.Save()"
if errorlevel 1 (
  echo Could not create shortcut. Run START.bat directly.
) else (
  echo LibraryDesk shortcut created on your desktop. Keep this extracted folder in its current location.
)
pause
