@echo off
REM ─────────────────────────────────────────────────────────────────
REM  WCAG Explorer Extension — Deregistratie
REM
REM  Verwijdert de shell extension uit het Windows register.
REM  Moet als Administrator worden uitgevoerd.
REM ─────────────────────────────────────────────────────────────────

echo.
echo  WCAG Toegankelijkheidscontrole — Shell Extension Deregistratie
echo  ──────────────────────────────────────────────────────────────
echo.

net session >nul 2>&1
if %errorLevel% neq 0 (
    echo  [FOUT] Dit script vereist Administrator-rechten.
    echo         Klik rechts op dit bestand en kies "Als administrator uitvoeren".
    echo.
    pause
    exit /b 1
)

set "COMHOST=%~dp0WcagExplorerExtension.comhost.dll"

echo  Deregistreren van WCAG Explorer Shell Extension...
echo.

REM Deregistreer COM server
if exist "%COMHOST%" (
    regsvr32 /u /s "%COMHOST%"
)

REM Verwijder registersleutels
reg delete "HKLM\SOFTWARE\Classes\CLSID\{A7B3C4D5-E6F7-4A8B-9C0D-1E2F3A4B5C6D}" /f >nul 2>&1
reg delete "HKLM\SOFTWARE\Classes\.docx\shellex\ContextMenuHandlers\WcagChecker" /f >nul 2>&1
reg delete "HKLM\SOFTWARE\Microsoft\Windows\CurrentVersion\Shell Extensions\Approved" /v "{A7B3C4D5-E6F7-4A8B-9C0D-1E2F3A4B5C6D}" /f >nul 2>&1

echo  [OK] Deregistratie geslaagd!
echo.
echo  Herstart Windows Verkenner om de wijzigingen door te voeren.
echo.
pause
