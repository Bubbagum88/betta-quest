<#
.SYNOPSIS
  One-shot headset test for the system-hooks module-free SystemUX install
  (see ../README.md). Runs the whole sequence — arm, install, two reboots,
  verify — instead of pasting each adb command by hand across two reboots.

.DESCRIPTION
  Assumes: device already connected (wireless or USB), rooted (Magisk),
  the system-hooks APK already installed and enabled in LSPosed Manager
  with the "System Framework" scope ticked, and the headset already
  rebooted once after that so the module is loaded. This script does not
  do that part — LSPosed Manager's scope toggle is a one-time setup step
  with no adb equivalent.

  Run from the folder that holds adb.exe (isaac runs `.\adb`, not bare `adb`).

.PARAMETER SystemuxApk
  Path to the Betta-signed systemux APK to install over Meta's SystemUX
  (e.g. betta-systemux-r<run>-<sha>.apk).

.PARAMETER Serial
  Optional adb -s target, when more than one device/connection is present.

.PARAMETER LogOut
  Where to write the filtered logcat. Defaults to a timestamped file next
  to this script.

.EXAMPLE
  .\run-headset-test.ps1 -SystemuxApk C:\Users\Isaac\Downloads\betta-systemux-r162-abc1234.apk
#>
param(
    [Parameter(Mandatory = $true)]
    [string]$SystemuxApk,

    [string]$Serial,

    [string]$LogOut = "run-headset-test-$(Get-Date -Format yyyyMMdd-HHmmss).txt"
)

$ErrorActionPreference = "Stop"

function Adb {
    param([string[]]$Args)
    if ($Serial) {
        & .\adb -s $Serial @Args
    } else {
        & .\adb @Args
    }
}

function WaitForBoot {
    Write-Host "Waiting for the device to come back..."
    Adb @("wait-for-device") | Out-Null
    # wait-for-device returns once adbd is up, which can be before the
    # framework has finished booting; poll sys.boot_completed too.
    $booted = $false
    for ($i = 0; $i -lt 60; $i++) {
        $prop = (Adb @("shell", "getprop", "sys.boot_completed")).Trim()
        if ($prop -eq "1") { $booted = $true; break }
        Start-Sleep -Seconds 2
    }
    if (-not $booted) {
        Write-Warning "sys.boot_completed never read 1 after 2 minutes; continuing anyway."
    } else {
        Write-Host "Boot completed."
    }
}

if (-not (Test-Path $SystemuxApk)) {
    throw "Systemux APK not found: $SystemuxApk"
}

Write-Host "=== 1. Arm the hooks (persist.betta.systemux_slot=1) ==="
Adb @("shell", "su", "-c", "resetprop persist.betta.systemux_slot 1")

Write-Host "=== 2. Install Betta over Meta's SystemUX ==="
Adb @("install", "-r", $SystemuxApk)

Write-Host "=== 3. First reboot (does the update survive the re-scan?) ==="
Adb @("reboot")
WaitForBoot

$pathAfterFirst = Adb @("shell", "pm", "path", "com.oculus.systemux")
Write-Host "pm path after reboot 1: $pathAfterFirst"

Write-Host "=== 4. Second reboot (still there?) ==="
Adb @("reboot")
WaitForBoot

$pathAfterSecond = Adb @("shell", "pm", "path", "com.oculus.systemux")
Write-Host "pm path after reboot 2: $pathAfterSecond"

Write-Host "=== 5. Collecting logcat (BettaSystemHooks / verifyFirstPartyUID) ==="
$log = Adb @("logcat", "-d")
$log | Select-String -Pattern "BettaSystemHooks|verifyFirstPartyUID" | Out-File -FilePath $LogOut -Encoding utf8
Write-Host "Filtered log written to $LogOut"

Write-Host ""
Write-Host "=== Result ==="
if ($pathAfterSecond -match "/data/") {
    Write-Host "HELD across two reboots: $pathAfterSecond" -ForegroundColor Green
} elseif ($pathAfterSecond -match "/system/") {
    Write-Host "DROPPED BACK to Meta's /system copy: $pathAfterSecond" -ForegroundColor Yellow
    Write-Host "The boot re-scan undid the install. See $LogOut and the README's" -ForegroundColor Yellow
    Write-Host "compareSignatures note before retrying." -ForegroundColor Yellow
} else {
    Write-Host "Unexpected pm path output, check manually: $pathAfterSecond" -ForegroundColor Red
}

Write-Host ""
Write-Host "Rollback (no root needed): .\adb uninstall com.oculus.systemux"
