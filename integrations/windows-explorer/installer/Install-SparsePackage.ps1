# ─────────────────────────────────────────────────────────────────────────────
# WCAG Explorer Extension — Windows 11 Sparse Package Registratie
#
# Dit script registreert het sparse package zodat de WCAG-optie
# verschijnt in het nieuwe Windows 11 contextmenu (naast het
# klassieke "Meer opties weergeven" menu).
#
# Vereisten:
#   - Windows 10 versie 2004+ of Windows 11
#   - Het .msix bestand is gesigneerd met een vertrouwd certificaat
#   - Administrator-rechten
# ─────────────────────────────────────────────────────────────────────────────

#Requires -RunAsAdministrator

param(
    [Parameter(Mandatory=$false)]
    [string]$InstallPath = $PSScriptRoot,

    [Parameter(Mandatory=$false)]
    [switch]$Uninstall
)

$ErrorActionPreference = "Stop"

$PackageName = "NlOverheid.Wcag.ExplorerExtension"
$MsixFile    = Join-Path $InstallPath "WcagExplorer.msix"

Write-Host ""
Write-Host "  WCAG Toegankelijkheidscontrole — Sparse Package" -ForegroundColor Cyan
Write-Host "  ────────────────────────────────────────────────" -ForegroundColor DarkGray
Write-Host ""

# ─── Deïnstallatie ────────────────────────────────────────────────────────

if ($Uninstall) {
    Write-Host "  Verwijderen van sparse package..." -ForegroundColor Yellow

    $existing = Get-AppxPackage -Name $PackageName -ErrorAction SilentlyContinue
    if ($existing) {
        Remove-AppxPackage -Package $existing.PackageFullName
        Write-Host "  [OK] Sparse package verwijderd." -ForegroundColor Green
    } else {
        Write-Host "  [INFO] Sparse package was niet geïnstalleerd." -ForegroundColor Gray
    }

    Write-Host ""
    Write-Host "  Herstart Windows Verkenner om de wijzigingen door te voeren."
    Write-Host ""
    exit 0
}

# ─── Installatie ──────────────────────────────────────────────────────────

if (-not (Test-Path $MsixFile)) {
    Write-Host "  [FOUT] $MsixFile niet gevonden." -ForegroundColor Red
    Write-Host "         Bouw eerst het project met build.bat" -ForegroundColor Red
    Write-Host ""
    exit 1
}

# Controleer of het package al geïnstalleerd is
$existing = Get-AppxPackage -Name $PackageName -ErrorAction SilentlyContinue
if ($existing) {
    Write-Host "  Bestaand package gevonden: $($existing.PackageFullName)" -ForegroundColor Yellow
    Write-Host "  Bijwerken..." -ForegroundColor Yellow
    Remove-AppxPackage -Package $existing.PackageFullName
}

Write-Host "  Registreren van sparse package..." -ForegroundColor Yellow
Write-Host "  Bron: $MsixFile" -ForegroundColor DarkGray
Write-Host "  ExternalLocation: $InstallPath" -ForegroundColor DarkGray
Write-Host ""

try {
    # Registreer als sparse package met ExternalLocation
    # Dit geeft de extensie een "app identity" voor Windows 11
    Add-AppxPackage -Path $MsixFile -ExternalLocation $InstallPath

    Write-Host "  [OK] Sparse package geregistreerd!" -ForegroundColor Green
    Write-Host ""
    Write-Host "  De optie 'WCAG Toegankelijkheid' verschijnt nu in het" -ForegroundColor White
    Write-Host "  rechtermuisknopmenu van .docx bestanden in Windows 11." -ForegroundColor White
    Write-Host ""
    Write-Host "  Herstart Windows Verkenner als het menu niet meteen zichtbaar is." -ForegroundColor Gray
}
catch {
    Write-Host "  [FOUT] Registratie mislukt:" -ForegroundColor Red
    Write-Host "  $($_.Exception.Message)" -ForegroundColor Red
    Write-Host ""
    Write-Host "  Mogelijke oorzaken:" -ForegroundColor Yellow
    Write-Host "  - Het .msix bestand is niet gesigneerd met een vertrouwd certificaat" -ForegroundColor Yellow
    Write-Host "  - Windows-versie ondersteunt geen sparse packages (< 10.0.19041)" -ForegroundColor Yellow
    Write-Host ""
    exit 1
}
