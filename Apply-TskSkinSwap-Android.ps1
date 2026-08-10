[CmdletBinding()]
param(
    [string[]]$CharacterId,
    [string]$SourceApk,
    [switch]$DryRun,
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

$installer = Join-Path $toolRoot 'android\installer.py'
$apkBuilder = Join-Path $toolRoot 'Build-TskSkinSwap-AndroidApk.ps1'
$patchedApk = Join-Path $toolRoot '.tools\android-output\TskSkinSwap-Android-current-patched.apk'
$releaseRuntime = Join-Path $toolRoot 'android\runtime\tskskinswap.js'
$developmentRuntime = Join-Path $toolRoot 'android\dist\tskskinswap.js'
$runtime = if (Test-Path $releaseRuntime) { $releaseRuntime } else { $developmentRuntime }
$resolvedSourceApkArgument = if ($SourceApk) {
    (Resolve-Path -LiteralPath $SourceApk).Path
} else {
    $null
}
[void](Set-TskAndroidWorkingDirectory)
$adbExe = Get-TskAndroidAdb -ToolRoot $toolRoot
$pythonExe = Get-TskAndroidPython -ToolRoot $toolRoot
Start-TskAdbServer -AdbExe $adbExe

if (-not (Test-Path $runtime)) {
    $npm = Get-Command npm.cmd -ErrorAction SilentlyContinue
    if (-not $npm) {
        throw 'Compiled Android runtime is missing. Use a release package or install Node.js to build from source.'
    }
    Push-Location (Join-Path $toolRoot 'android')
    try {
        & $npm.Source install
        if ($LASTEXITCODE -ne 0) { throw 'npm install failed.' }
        & $npm.Source run build
        if ($LASTEXITCODE -ne 0) { throw 'Android runtime build failed.' }
    } finally {
        Pop-Location
    }
}

[void](Wait-TskAuthorizedAndroidDevice -AdbExe $adbExe)
$legacyPackage = 'jp.co.fanzagames.twinklestarknightsx_a_mod'
$currentPackage = 'jp.co.fanzagames.twinklestarknightsx_a.mod'
$installerMarkerName = 'installed-by-tskskinswap-v1'

function Test-TskPackageInstalled {
    param([Parameter(Mandatory = $true)][string]$Name)
    return ((& $adbExe shell pm path $Name 2>$null) -like 'package:*')
}

function Get-TskPackageVersion {
    param([Parameter(Mandatory = $true)][string]$Name)
    $details = & $adbExe shell dumpsys package $Name
    $line = $details | Where-Object { $_ -match '^\s*versionName=(\S+)\s*$' } | Select-Object -First 1
    if (-not $line -or $line -notmatch '^\s*versionName=(\S+)\s*$') {
        throw "Unable to read the Android game version for $Name."
    }
    return $Matches[1]
}

function Test-TskPackageInstalledByThisTool {
    param([Parameter(Mandatory = $true)][string]$Name)
    $marker = "/sdcard/Android/data/$Name/files/tskskinswap/$installerMarkerName"
    return ((& $adbExe shell "if [ -f '$marker' ]; then echo READY; fi") -eq 'READY')
}

$installedVersions = @{}
foreach ($candidate in @($legacyPackage, $currentPackage)) {
    if (Test-TskPackageInstalled -Name $candidate) {
        $installedVersions[$candidate] = Get-TskPackageVersion -Name $candidate
    }
}

function Install-TskPatchedApk {
    $previousPreference = $ErrorActionPreference
    try {
        $ErrorActionPreference = 'Continue'
        $output = @(& $adbExe install -r $patchedApk 2>&1)
        $exitCode = $LASTEXITCODE
    } finally {
        $ErrorActionPreference = $previousPreference
    }
    if ($exitCode -ne 0) {
        $reason = ($output | ForEach-Object { $_.ToString() }) -join [Environment]::NewLine
        if ($reason -match 'INSTALL_FAILED_UPDATE_INCOMPATIBLE') {
            $marker = "/sdcard/Android/data/$package/files/tskskinswap/$installerMarkerName"
            & $adbExe shell "rm -f '$marker'" 2>$null | Out-Null
            throw "The installed compatible app uses a different signature. It was not uninstalled and its data is safe. Run the latest BAT again; it will use a side-by-side compatible package and reuse the existing game cache.`n$reason"
        }
        throw "ADB refused the patched APK. The existing app was not uninstalled.`n$reason"
    }
    $output | Write-Host
    $markerRoot = "/sdcard/Android/data/$package/files/tskskinswap"
    & $adbExe shell "mkdir -p '$markerRoot'; touch '$markerRoot/$installerMarkerName'" | Out-Null
    if ($LASTEXITCODE -ne 0) {
        throw 'The patched APK was installed, but its installation marker could not be written.'
    }
}

function Confirm-TskPhoneReadyForInstall {
    Write-TskAndroidUserMessage -Key 'readyForFinalInstall' -Fallback @(
        '',
        '================ ACTION REQUIRED ON YOUR PHONE ================',
        'The resources are ready. Unlock the phone and keep the screen on.',
        'The phone may ask for permission to install through USB. Allow it.',
        'When the phone is ready, return to this window and press Enter.',
        '================================================================'
    )
    [void](Read-Host)
    [void](Wait-TskAuthorizedAndroidDevice -AdbExe $adbExe)
}

function Start-TskAndroidGame {
    & $adbExe shell "monkey -p $package -c android.intent.category.LAUNCHER 1 >/dev/null" | Out-Null
    Start-Sleep -Seconds 2
    $gamePid = (& $adbExe shell pidof $package).Trim()
    if (-not $gamePid) {
        throw 'Installation finished, but the game did not start on the phone.'
    }
}

function Copy-TskReusableAndroidData {
    param(
        [Parameter(Mandatory = $true)][string]$SourcePackage,
        [Parameter(Mandatory = $true)][string]$DestinationPackage
    )
    if ($SourcePackage -eq $DestinationPackage) { return }
    Write-Host 'Copying the existing Unity cache and downloaded MOD resources to the new app...'
    $sourceFiles = "/sdcard/Android/data/$SourcePackage/files"
    $destinationFiles = "/sdcard/Android/data/$DestinationPackage/files"
    $command = @"
mkdir -p '$destinationFiles/UnityCache' '$destinationFiles/tskskinswap/bundles'
if [ -d '$sourceFiles/UnityCache' ]; then cp -R '$sourceFiles/UnityCache/.' '$destinationFiles/UnityCache/'; fi
if [ -d '$sourceFiles/tskskinswap/bundles' ]; then cp -R '$sourceFiles/tskskinswap/bundles/.' '$destinationFiles/tskskinswap/bundles/'; fi
"@ -replace "`r?`n", '; '
    & $adbExe shell $command | Out-Null
    if ($LASTEXITCODE -ne 0) {
        throw 'Unable to copy the existing Android game cache to the new compatible app.'
    }
}

if (-not $DryRun) {
    if ($SourceApk) {
        if ($installedVersions.Count -eq 0) {
            throw 'A source APK can only be supplied when a supported Android package is already installed.'
        }
        $resolvedSourceApk = $resolvedSourceApkArgument
        $package = if ($installedVersions.ContainsKey($legacyPackage)) { $legacyPackage } else { $currentPackage }
        $targetPackageVersion = [string]$installedVersions[$package]
    } else {
        $currentPackageOwned = $installedVersions.ContainsKey($currentPackage) -and
            (Test-TskPackageInstalledByThisTool -Name $currentPackage)
        $preferredPackage = if ($installedVersions.ContainsKey($legacyPackage)) {
            $legacyPackage
        } elseif ($currentPackageOwned) {
            $currentPackage
        } else {
            $null
        }
        $requiredPackage = if ($installedVersions.ContainsKey($currentPackage) -and
            -not $currentPackageOwned -and
            -not $installedVersions.ContainsKey($legacyPackage)) {
            $legacyPackage
        } else {
            $null
        }
        $minimumVersion = if ($preferredPackage) {
            [string]$installedVersions[$preferredPackage]
        } elseif ($installedVersions.ContainsKey($currentPackage)) {
            [string]$installedVersions[$currentPackage]
        } else {
            $null
        }
        $source = Get-TskCompatibleSourceApk `
            -ToolRoot $toolRoot `
            -PythonExe $pythonExe `
            -MinimumVersionName $minimumVersion `
            -RequiredPackageName $requiredPackage `
            -PreferredPackageName $preferredPackage
        $resolvedSourceApk = $source.Path
        $targetPackageVersion = [string]$source.Metadata.versionName
        $package = [string]$source.Metadata.packageName
    }
    & $apkBuilder `
        -InputApk $resolvedSourceApk `
        -OutputApk $patchedApk `
        -RuntimeScript $runtime `
        -ExpectedVersionName $targetPackageVersion `
        -SkipRuntimeBuild `
        -Adb $adbExe
    if ($LASTEXITCODE -ne 0) { throw 'Compatible APK patching or installation failed.' }
    [void](Wait-TskAuthorizedAndroidDevice -AdbExe $adbExe)
    $packageWasInstalled = $installedVersions.ContainsKey($package)
    $installedPackageVersion = if ($packageWasInstalled) {
        [string]$installedVersions[$package]
    } else {
        $null
    }
    if ($packageWasInstalled) {
        & $adbExe shell am force-stop $package | Out-Null
    }

    if (-not $packageWasInstalled -or
        [version]$targetPackageVersion -gt [version]$installedPackageVersion) {
        Confirm-TskPhoneReadyForInstall
        Install-TskPatchedApk
        if (-not $packageWasInstalled -and $installedVersions.Count -gt 0) {
            $migrationSource = if ($installedVersions.ContainsKey($legacyPackage)) {
                $legacyPackage
            } else {
                $currentPackage
            }
            Copy-TskReusableAndroidData `
                -SourcePackage $migrationSource `
                -DestinationPackage $package
        }
        Start-TskAndroidGame
        Write-TskAndroidUserMessage `
            -Key 'compatibleAppUpdated' `
            -Fallback @(
                '',
                'The compatible Android app was updated and the game was started.',
                'Finish the in-game update, close the game, and run this BAT again.',
                'The MOD installation is not complete yet.'
            ) `
            -Color Yellow
        exit 10
    }
} else {
    $package = if ($installedVersions.ContainsKey($legacyPackage)) {
        $legacyPackage
    } elseif ($installedVersions.ContainsKey($currentPackage)) {
        $currentPackage
    } else {
        throw 'No supported Android package is installed.'
    }
    $installedPackageVersion = [string]$installedVersions[$package]
}

$catalog = "/sdcard/Android/data/$package/files/com.unity.addressables/catalog_0.0.0.json"
$catalogReady = & $adbExe shell "if [ -f '$catalog' ]; then echo READY; fi"
if ($catalogReady -ne 'READY') {
    throw 'Launch the game on the phone, finish its initial data download and update, close it, and run this BAT again.'
}

$arguments = @(
    $installer,
    '--adb', $adbExe,
    '--package', $package,
    '--embedded-runtime',
    '--output-dir', (Join-Path $toolRoot 'downloaded\android')
)
foreach ($id in $CharacterId) {
    $arguments += @('--character-id', $id)
}
if ($DryRun) { $arguments += '--dry-run' }
if (-not $DryRun) {
    $arguments += @('--package-version-name', $targetPackageVersion, '--no-restart')
} elseif ($NoRestart) {
    $arguments += '--no-restart'
}

& $pythonExe @arguments
$installerExitCode = $LASTEXITCODE
if ($installerExitCode -ne 0 -or $DryRun) {
    exit $installerExitCode
}

Confirm-TskPhoneReadyForInstall
Install-TskPatchedApk
if (-not $NoRestart) {
    Start-TskAndroidGame
    Write-TskAndroidUserMessage `
        -Key 'installationCompleted' `
        -Fallback @(
            '',
            '================ INSTALLATION COMPLETED ================',
            'The Android MOD is installed and the game was started on the phone.',
            '========================================================'
        ) `
        -Color Green
} else {
    Write-TskAndroidUserMessage `
        -Key 'installationCompletedNoRestart' `
        -Fallback @('Android MOD installation completed. Automatic game start was disabled.') `
        -Color Green
}
