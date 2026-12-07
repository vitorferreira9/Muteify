# Muteify device helpers for BlueStacks (or any ADB device).
# Usage:  . .\scripts\device.ps1 ; Install-Muteify ; Start-Muteify ; Save-Screen home
# Set $env:MUTEIFY_DEVICE to override the serial (default: BlueStacks at 127.0.0.1:6610).

$ErrorActionPreference = 'Stop'
$script:Root = Split-Path -Parent $PSScriptRoot
$script:Adb = Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe'
$script:Device = if ($env:MUTEIFY_DEVICE) { $env:MUTEIFY_DEVICE } else { '127.0.0.1:6610' }
$script:Package = 'com.muteify.app'

function Invoke-Adb { & $script:Adb -s $script:Device @args }

function Connect-Device {
    & $script:Adb connect $script:Device | Out-Host
    Invoke-Adb get-state
}

function Build-Muteify {
    if (-not $env:JAVA_HOME) { $env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-25.0.4.101-hotspot' }
    Push-Location $script:Root
    try { .\gradlew.bat assembleDebug --console=plain | Select-String 'BUILD|^e:|FAILED' | ForEach-Object Line }
    finally { Pop-Location }
}

# Reinstall keeping app data (-r), as the device may hold the user's own library.
function Install-Muteify {
    $apk = Join-Path $script:Root 'app\build\outputs\apk\debug\app-debug.apk'
    # -d: debug builds have versionCode 1, lower than release or updater test builds.
    Invoke-Adb install -r -d $apk
}

function Start-Muteify {
    Invoke-Adb logcat -c
    Invoke-Adb shell am start -W -n "$script:Package/.MainActivity"
}

function Stop-Muteify { Invoke-Adb shell am force-stop $script:Package }

function Save-Screen([string]$Name) {
    $dir = Join-Path $script:Root 'screenshots'
    New-Item -ItemType Directory -Force $dir | Out-Null
    Invoke-Adb shell screencap -p /sdcard/muteify-screen.png
    Invoke-Adb pull /sdcard/muteify-screen.png (Join-Path $dir "$Name.png") | Out-Null
    Join-Path $dir "$Name.png"
}

# Errors from the app process and the runtime since the last Start-Muteify.
function Get-MuteifyErrors {
    $appPid = (Invoke-Adb shell pidof $script:Package)
    Invoke-Adb logcat -d '*:E' | Select-String -Pattern "FATAL|AndroidRuntime|$script:Package|\b$appPid\b"
}

# Taps the center of the first UI node whose text or content-desc contains $Text.
function Invoke-TapText([string]$Text) {
    Invoke-Adb shell uiautomator dump /sdcard/muteify-ui.xml | Out-Null
    [xml]$ui = Invoke-Adb shell cat /sdcard/muteify-ui.xml
    $nodes = $ui.SelectNodes('//node')
    # Exact, case-sensitive match first; substring only as a fallback.
    $node = $nodes | Where-Object { $_.text -ceq $Text -or $_.'content-desc' -ceq $Text } | Select-Object -First 1
    if (-not $node) {
        $node = $nodes | Where-Object { $_.text -clike "*$Text*" -or $_.'content-desc' -clike "*$Text*" } |
            Select-Object -First 1
    }
    if (-not $node) { throw "No node with text '$Text'" }
    $n = [regex]::Matches($node.bounds, '\d+') | ForEach-Object { [int]$_.Value }
    Invoke-Adb shell input tap ([int](($n[0] + $n[2]) / 2)) ([int](($n[1] + $n[3]) / 2))
}

function Send-Text([string]$Text) {
    # adb "input text" needs spaces as %s; single quotes keep ( ) & ; from the device shell.
    $escaped = ($Text -replace ' ', '%s') -replace "'", "'\''"
    Invoke-Adb shell "input text '$escaped'"
}
