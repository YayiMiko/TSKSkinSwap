[CmdletBinding()]
param(
    [string]$Package,
    [switch]$RemoveBundles,
    [switch]$NoRestart
)

$ErrorActionPreference = 'Stop'
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12

$toolRoot = $PSScriptRoot
$commonTools = Join-Path $toolRoot 'Android-Tools.ps1'
if (-not (Test-Path $commonTools)) {
    throw 'Android-Tools.ps1 is missing. Extract the entire release ZIP and retry.'
}
. $commonTools

if ($Package -and $Package -notmatch '^[A-Za-z0-9._]+$') {
    throw 'Invalid Android package name.'
}
[void](Set-TskAndroidWorkingDirectory)
$adbExe = Get-TskAndroidAdb -ToolRoot $toolRoot
Start-TskAdbServer -AdbExe $adbExe

[void](Wait-TskAuthorizedAndroidDevice -AdbExe $adbExe)
$supportedPackages = @(
    'jp.co.fanzagames.twinklestarknightsx_a_mod',
    'jp.co.fanzagames.twinklestarknightsx_a.mod'
)
if (-not $Package) {
    $installed = @($supportedPackages | Where-Object {
        ((& $adbExe shell pm path $_ 2>$null) -like 'package:*')
    })
    if ($installed.Count -eq 0) {
        throw 'No supported Android package is installed.'
    }
    $withMappings = @($installed | Where-Object {
        $path = "/sdcard/Android/data/$_/files/tskskinswap/mappings.json"
        (& $adbExe shell "if [ -f '$path' ]; then echo READY; fi") -eq 'READY'
    })
    $Package = if ($withMappings.Count -eq 1) { $withMappings[0] } else { $installed[0] }
}
if (-not ((& $adbExe shell pm path $Package 2>$null) -like 'package:*')) {
    throw "Android package is not installed: $Package"
}

$packageDetails = & $adbExe shell dumpsys package $Package
$versionNameLine = $packageDetails | Where-Object { $_ -match '^\s*versionName=(\S+)\s*$' } | Select-Object -First 1
if (-not $versionNameLine -or $versionNameLine -notmatch '^\s*versionName=(\S+)\s*$') {
    throw 'Unable to read the installed Android package version.'
}
$installedVersionName = $Matches[1]
$pythonExe = Get-TskAndroidPython -ToolRoot $toolRoot
$source = Get-TskCompatibleSourceApk `
    -ToolRoot $toolRoot `
    -PythonExe $pythonExe `
    -RequiredVersionName $installedVersionName `
    -RequiredPackageName $Package
$metadata = $source.Metadata
$sourceApk = $source.Path
$apkBuilder = Join-Path $toolRoot 'Build-TskSkinSwap-AndroidApk.ps1'
$restoredApk = Join-Path $toolRoot '.tools\android-output\TskSkinSwap-Android-translation-only.apk'
if ($installedVersionName -ne [string]$metadata.versionName) {
    throw 'The compatible APK does not match the installed game version. Use a TskSkinSwap package that supports the installed version.'
}

$filesRoot = "/sdcard/Android/data/$Package/files"
$modRoot = "$filesRoot/tskskinswap"
& $adbExe shell am force-stop $Package | Out-Null
& $apkBuilder `
    -InputApk $sourceApk `
    -OutputApk $restoredApk `
    -ExpectedVersionName $installedVersionName `
    -TranslationOnly `
    -SkipRuntimeBuild `
    -Adb $adbExe
if ($LASTEXITCODE -ne 0) { throw 'Unable to prepare the restored Android package.' }
& $adbExe install -r $restoredApk
if ($LASTEXITCODE -ne 0) {
    throw 'ADB refused the original compatible APK. The installed app was not uninstalled.'
}
& $adbExe shell "rm -f '$filesRoot/frida-scripts/tskskinswap.js' '$modRoot/mappings.json' '$modRoot/runtime.log'" | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'Unable to remove the Android runtime files.' }

if ($RemoveBundles) {
    & $adbExe shell "rm -rf '$modRoot/bundles'" | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'Unable to remove the downloaded Android bundles.' }
    Write-Host 'The compatible APK was restored and downloaded transform bundles were removed.'
} else {
    Write-Host 'The compatible APK was restored. Downloaded transform bundles were kept for reuse.'
}

if (-not $NoRestart) {
    & $adbExe shell "monkey -p $Package -c android.intent.category.LAUNCHER 1 >/dev/null" | Out-Null
    Start-Sleep -Seconds 2
    $gamePid = (& $adbExe shell pidof $Package).Trim()
    if (-not $gamePid) {
        throw 'Restore finished, but the game did not start on the phone.'
    }
}
