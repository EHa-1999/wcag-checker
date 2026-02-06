@echo off
REM ─────────────────────────────────────────────────────────────────
REM  WCAG Explorer Extension — Build Script
REM
REM  Bouwt de shell extension en bereidt het installatiepakket voor.
REM  Vereisten: .NET 8 SDK, Windows SDK (voor makeappx.exe)
REM ─────────────────────────────────────────────────────────────────

echo.
echo  ╔══════════════════════════════════════════════════════════╗
echo  ║  WCAG Toegankelijkheidscontrole — Explorer Extension    ║
echo  ║  Build Script                                           ║
echo  ╚══════════════════════════════════════════════════════════╝
echo.

REM ─── Stap 1: .NET build ────────────────────────────────────────
echo  [1/4] Bouwen van de shell extension...

cd /d "%~dp0src"

dotnet build -c Release

if %errorLevel% neq 0 (
    echo  [FOUT] Build mislukt.
    exit /b 1
)

echo  [OK] Build geslaagd.
echo.

REM ─── Stap 2: Kopieer naar dist ────────────────────────────────
echo  [2/4] Bestanden kopiëren naar dist/...

set "DIST=%~dp0dist"
set "BUILD=%~dp0src\bin\Release\net8.0-windows"

if exist "%DIST%" rmdir /s /q "%DIST%"
mkdir "%DIST%"

copy "%BUILD%\WcagExplorerExtension.dll" "%DIST%\" >nul
copy "%BUILD%\WcagExplorerExtension.comhost.dll" "%DIST%\" >nul
copy "%BUILD%\SharpShell.dll" "%DIST%\" >nul
copy "%BUILD%\WcagExplorerExtension.deps.json" "%DIST%\" >nul
copy "%BUILD%\WcagExplorerExtension.runtimeconfig.json" "%DIST%\" >nul

REM Kopieer registratie-scripts
copy "%~dp0installer\Register.bat" "%DIST%\" >nul
copy "%~dp0installer\Unregister.bat" "%DIST%\" >nul

echo  [OK] Bestanden gekopieerd naar dist/
echo.

REM ─── Stap 3: Sparse Package (optioneel, voor Windows 11) ──────
echo  [3/4] Sparse Package bouwen (Windows 11)...

set "SPARSE=%~dp0sparse-package"

REM Controleer of makeappx beschikbaar is
where makeappx.exe >nul 2>&1
if %errorLevel% neq 0 (
    echo  [SKIP] makeappx.exe niet gevonden. Sparse Package overgeslagen.
    echo         Installeer de Windows SDK voor Windows 11 ondersteuning.
    echo.
    goto :step4
)

REM Kopieer DLL's naar sparse-package map voor packaging
copy "%DIST%\WcagExplorerExtension.dll" "%SPARSE%\" >nul
copy "%DIST%\WcagExplorerExtension.comhost.dll" "%SPARSE%\" >nul
copy "%DIST%\SharpShell.dll" "%SPARSE%\" >nul
copy "%DIST%\WcagExplorerExtension.deps.json" "%SPARSE%\" >nul
copy "%DIST%\WcagExplorerExtension.runtimeconfig.json" "%SPARSE%\" >nul

REM Maak Assets map aan als die niet bestaat
if not exist "%SPARSE%\Assets" mkdir "%SPARSE%\Assets"

makeappx.exe pack /d "%SPARSE%" /p "%DIST%\WcagExplorer.msix" /o

if %errorLevel% neq 0 (
    echo  [WARN] Sparse Package bouwen mislukt. Windows 11 menu werkt niet.
    echo         De extensie werkt nog wel onder "Meer opties weergeven".
    echo.
) else (
    echo  [OK] Sparse Package aangemaakt: dist/WcagExplorer.msix
    echo.
    echo  Let op: het .msix bestand moet nog worden gesigneerd:
    echo    signtool.exe sign /fd SHA256 /a /f cert.pfx /p ww WcagExplorer.msix
    echo.
)

:step4
REM ─── Stap 4: Overzicht ────────────────────────────────────────
echo  [4/4] Build compleet!
echo.
echo  Inhoud van dist/:
echo  ─────────────────────────────────────────────────────────────
dir /b "%DIST%"
echo.
echo  Installatie:
echo    1. Kopieer dist/ naar de gewenste locatie
echo    2. Voer Register.bat uit als Administrator
echo    3. Herstart Windows Verkenner
echo.
echo  Windows 11 (optioneel):
echo    4. Signeer WcagExplorer.msix met een geldig certificaat
echo    5. Registreer het sparse package via PowerShell:
echo       Add-AppxPackage -Path WcagExplorer.msix -ExternalLocation "C:\pad\naar\dist"
echo.
pause
