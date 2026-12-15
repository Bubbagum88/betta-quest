# Betta app smoke test (the automatable part of RELEASING.md step 2).
#
# NOT YET RUN ON A HEADSET. Written without one; the first run may need fixes.
# Anything it prints is a finding, not proof that the release works: it does
# not replace looking at the headset.
#
# Run from the folder that holds adb.exe:
#   cd E:\Projects\quest1-root-project\tools\platform-tools
#   powershell -ExecutionPolicy Bypass -File <path to this file> -Serial 192.168.1.95:5555 -Apk <path to betta APK>
#
# What it does: records the device and the installed Betta version, installs the
# APK over the old one (adb install -r, so pins and settings stay), starts the
# app's main activity, waits, and reports whether the process is still alive and
# whether logcat shows a crash for Betta. Logs are saved to -Out.
# It does not reboot, flash a module, touch Magisk, or use passthrough.
param(
    [Parameter(Mandatory = $true)][string]$Serial,
    [Parameter(Mandatory = $true)][string]$Apk,
    [string]$Package = 'io.github.bubbagum88.betta',
    [string]$Activity = '.MainActivity',
    [int]$WaitSeconds = 20,
    [string]$Out = ('smoke-' + (Get-Date -Format 'yyyyMMdd-HHmmss'))
)

$ErrorActionPreference = 'Continue'
$adb = '.\adb.exe'
$failed = New-Object System.Collections.Generic.List[string]
New-Item -ItemType Directory -Force -Path $Out | Out-Null

function A { & $adb -s $Serial @args 2>&1 }
function Note($text) {
    $line = (Get-Date -Format 'HH:mm:ss') + '  ' + $text
    Write-Host $line
    Add-Content -Path (Join-Path $Out 'run.txt') -Value $line -Encoding utf8
}
function Fail($text) { $failed.Add($text); Note ('FAIL: ' + $text) }

if (-not (Test-Path $Apk)) { Write-Host "APK not found: $Apk"; exit 2 }
if (-not (Test-Path $adb)) { Write-Host "adb.exe not found in $(Get-Location); cd to platform-tools first."; exit 2 }

$state = (A get-state | Out-String).Trim()
if ($state -ne 'device') { Write-Host "Device $Serial is not ready (get-state: $state). Connect it first."; exit 2 }

# 1. Record what we are testing on.
Note ('device: ' + (A shell getprop ro.product.model | Out-String).Trim() + ', build ' + (A shell getprop ro.build.fingerprint | Out-String).Trim())
$before = (A shell dumpsys package $Package | Select-String 'versionName|versionCode' | Out-String).Trim()
Note ('installed before: ' + ($(if ($before) { $before } else { 'nothing' })))
Note ('APK sha256: ' + (Get-FileHash $Apk -Algorithm SHA256).Hash)

# 2. Install over the old build. -r keeps data; it refuses a downgrade or another signing key.
A logcat -c | Out-Null
$install = (A install -r $Apk | Out-String).Trim()
Add-Content -Path (Join-Path $Out 'install.txt') -Value $install -Encoding utf8
if ($install -notmatch 'Success') { Fail ('install: ' + $install) }
$after = (A shell dumpsys package $Package | Select-String 'versionName|versionCode' | Out-String).Trim()
Note ('installed after: ' + $after)

# 3. Start the main activity and let it run.
if ($failed.Count -eq 0) {
    $start = (A shell am start -W -n ($Package + '/' + $Activity) | Out-String).Trim()
    Add-Content -Path (Join-Path $Out 'start.txt') -Value $start -Encoding utf8
    if ($start -match 'Error|Exception') { Fail ('start: ' + $start) }
    Start-Sleep -Seconds $WaitSeconds

    # 4. Still running?
    $pid1 = (A shell pidof $Package | Out-String).Trim()
    if (-not $pid1) { Fail ('process is not running ' + $WaitSeconds + ' s after start') } else { Note ('process alive, pid ' + $pid1) }
}

# 5. Crashes in this run's logcat.
$log = A logcat -d
$log | Out-File -FilePath (Join-Path $Out 'logcat.txt') -Encoding utf8
$crash = $log | Select-String -Pattern ('FATAL EXCEPTION|ANR in ' + [regex]::Escape($Package) + '|Process: ' + [regex]::Escape($Package) + '|am_crash.*' + [regex]::Escape($Package))
if ($crash) { Fail ('logcat shows a crash or ANR for ' + $Package + ' (see logcat.txt)'); $crash | Select-Object -First 5 | ForEach-Object { Note ('  ' + $_.Line) } }

Note ''
if ($failed.Count -eq 0) {
    Note 'No failures found by this script. Still to do by hand (RELEASING.md): open Betta as a 2D window and as a VrShell panel, check pins survived, read logcat.txt.'
    exit 0
}
Note ('' + $failed.Count + ' failure(s). Logs in ' + $Out)
exit 1
