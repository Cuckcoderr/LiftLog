<#
.SYNOPSIS
Replaces LiftLog's data on a device with about a month of made-up test data ending today.

.DESCRIPTION
ERASES all workouts, routines, cycles and body weights in the app on that device.
Settings such as the theme and unit are kept. Needs a debug build, because it writes
into the app's private storage with `run-as`.

.EXAMPLE
testdata\load.ps1                          # today is a training day with two routines
testdata\load.ps1 -Today rest              # today is a rest day with workouts to make up
testdata\load.ps1 -Device emulator-5554    # needed when several devices are connected
testdata\load.ps1 -Install                 # build and install the app first
#>
param(
    [ValidateSet("training","rest")][string]$Today = "training",
    [string]$Device,
    [switch]$Install
)
$ErrorActionPreference = "Stop"
$root = Split-Path $PSScriptRoot -Parent
$package = "com.liftlog.app"

$sdk = $env:ANDROID_HOME
$properties = Join-Path $root "local.properties"
if (-not $sdk -and (Test-Path $properties)) {
    $line = Get-Content $properties | Where-Object { $_ -match '^sdk\.dir=' } | Select-Object -First 1
    if ($line) { $sdk = ($line -replace '^sdk\.dir=', '') -replace '\\(.)', '$1' }
}
$adb = if ($sdk) { Join-Path $sdk "platform-tools\adb.exe" } else { "adb" }

if (-not $Device) {
    $found = @(& $adb devices | Select-String '^(\S+)\s+device$' | ForEach-Object { $_.Matches[0].Groups[1].Value })
    if ($found.Count -ne 1) { throw "Found $($found.Count) devices. Connect one, or pass -Device <serial>." }
    $Device = $found[0]
}
function Invoke-Adb {
    & $adb -s $Device @args
    if ($LASTEXITCODE -ne 0) { throw "adb $($args -join ' ') failed" }
}

# Dates are relative to the day of generation, so the data is rebuilt on every run.
Push-Location $root
try {
    $tasks = @("testDebugUnitTest", "--tests", "com.liftlog.app.TestDataGenerator", "--rerun")
    if ($Install) { $tasks = @("assembleDebug") + $tasks }
    & .\gradlew.bat @tasks --console=plain -q
    if ($LASTEXITCODE -ne 0) { throw "Gradle failed" }
} finally { Pop-Location }
$database = Join-Path $root "app\build\testdata\$Today-day.db"

if ($Install) { Invoke-Adb install -r (Join-Path $root "app\build\outputs\apk\debug\app-debug.apk") }
Invoke-Adb shell am force-stop $package
$staged = "/data/local/tmp/liftlog-testdata.db"
Invoke-Adb push $database $staged
Invoke-Adb shell run-as $package mkdir -p databases
Invoke-Adb shell run-as $package rm -f databases/journal.db databases/journal.db-journal databases/journal.db-wal databases/journal.db-shm
Invoke-Adb shell run-as $package cp $staged databases/journal.db
Invoke-Adb shell rm $staged
# Opening the app also refreshes its home screen widgets.
Invoke-Adb shell am start -W -n "$package/.MainActivity"
Write-Host "Loaded $Today-day test data on $Device."
