@echo off
REM ─────────────────────────────────────────────────────────────────
REM  WCAG Explorer Extension — Registratie
REM
REM  Registreert de shell extension in het Windows register.
REM  Moet als Administrator worden uitgevoerd.
REM ─────────────────────────────────────────────────────────────────

echo.
echo  WCAG Toegankelijkheidscontrole — Shell Extension Registratie
echo  ─────────────────────────────────────────────────────────────
echo.

REM Controleer Administrator-rechten
net session >nul 2>&1
if %errorLevel% neq 0 (
    echo  [FOUT] Dit script vereist Administrator-rechten.
    echo         Klik rechts op dit bestand en kies "Als administrator uitvoeren".
    echo.
    pause
    exit /b 1
)

REM Zoek de DLL in de huidige map
set "DLLPATH=%~dp0WcagExplorerExtension.dll"
set "COMHOST=%~dp0WcagExplorerExtension.comhost.dll"

if not exist "%DLLPATH%" (
    echo  [FOUT] WcagExplorerExtension.dll niet gevonden in %~dp0
    echo.
    pause
    exit /b 1
)

if not exist "%COMHOST%" (
    echo  [FOUT] WcagExplorerExtension.comhost.dll niet gevonden.
    echo         Zorg dat het project met EnableComHosting=true is gebouwd.
    echo.
    pause
    exit /b 1
)

echo  Registreren van WCAG Explorer Shell Extension...
echo.

REM Registreer de COM server via regsvr32
regsvr32 /s "%COMHOST%"

if %errorLevel% neq 0 (
    echo  [FOUT] Registratie mislukt. Controleer de foutmelding.
    echo.
    pause
    exit /b 1
)

REM Registreer de .docx associatie in het register
reg add "HKLM\SOFTWARE\Classes\CLSID\{A7B3C4D5-E6F7-4A8B-9C0D-1E2F3A4B5C6D}" /ve /d "WCAG Toegankelijkheidscontrole" /f >nul
reg add "HKLM\SOFTWARE\Classes\CLSID\{A7B3C4D5-E6F7-4A8B-9C0D-1E2F3A4B5C6D}\InprocServer32" /ve /d "%COMHOST%" /f >nul
reg add "HKLM\SOFTWARE\Classes\CLSID\{A7B3C4D5-E6F7-4A8B-9C0D-1E2F3A4B5C6D}\InprocServer32" /v "ThreadingModel" /d "Both" /f >nul

REM Context menu handler voor .docx
reg add "HKLM\SOFTWARE\Classes\.docx\shellex\ContextMenuHandlers\WcagChecker" /ve /d "{A7B3C4D5-E6F7-4A8B-9C0D-1E2F3A4B5C6D}" /f >nul

REM Approved Extensions (voor 64-bit systemen)
reg add "HKLM\SOFTWARE\Microsoft\Windows\CurrentVersion\Shell Extensions\Approved" /v "{A7B3C4D5-E6F7-4A8B-9C0D-1E2F3A4B5C6D}" /d "WCAG Toegankelijkheidscontrole" /f >nul

echo  [OK] Registratie geslaagd!
echo.
echo  De optie "WCAG Toegankelijkheid" verschijnt nu in het
echo  rechtermuisknopmenu van .docx bestanden.
echo.
echo  Let op: het kan nodig zijn om Windows Verkenner te herstarten.
echo  (Sluit alle Verkenner-vensters en open een nieuw venster)
echo.
pause
