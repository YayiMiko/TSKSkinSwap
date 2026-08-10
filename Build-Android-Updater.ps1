[CmdletBinding()]
param(
    [ValidateSet('Debug', 'Release')][string]$Configuration = 'Debug'
)

$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
$androidRoot = Join-Path $root 'android'
$updaterRoot = Join-Path $root 'android-updater'

Push-Location $androidRoot
try {
    & npm.cmd run build
    if ($LASTEXITCODE -ne 0) {
        throw 'Android runtime build failed.'
    }
} finally {
    Pop-Location
}

$gradle = Get-Command gradle.bat -ErrorAction SilentlyContinue
if (-not $gradle) {
    $localGradle = Join-Path $root '.tools\android-updater\gradle\bin\gradle.bat'
    if (Test-Path $localGradle) {
        $gradle = [pscustomobject]@{ Source = $localGradle }
    }
}
if (-not $gradle) {
    throw 'Gradle 8.9 was not found. Install Android Studio or place Gradle under .tools/android-updater/gradle.'
}
if (-not $env:JAVA_HOME) {
    $localJdkRoot = Join-Path $root '.tools\android-updater\jdk-clean'
    $localJava = Get-ChildItem -LiteralPath $localJdkRoot -Recurse -Filter java.exe -File -ErrorAction SilentlyContinue |
        Where-Object { $_.DirectoryName -like '*\bin' } |
        Select-Object -First 1
    if ($localJava) {
        $env:JAVA_HOME = Split-Path $localJava.DirectoryName -Parent
    }
}
if (-not $env:ANDROID_HOME -and -not $env:ANDROID_SDK_ROOT) {
    $localSdk = Join-Path $root '.tools\android-updater\sdk'
    if (Test-Path (Join-Path $localSdk 'platforms\android-35\android.jar')) {
        $env:ANDROID_HOME = $localSdk
    }
}

$task = if ($Configuration -eq 'Release') { 'assembleRelease' } else { 'assembleDebug' }
Push-Location $updaterRoot
try {
    & $gradle.Source --no-daemon $task
    if ($LASTEXITCODE -ne 0) {
        throw 'Android updater build failed.'
    }
} finally {
    Pop-Location
}

$variant = $Configuration.ToLowerInvariant()
$apk = Join-Path $updaterRoot "app\build\outputs\apk\$variant\app-$variant.apk"
Write-Host "Created updater APK: $apk"
