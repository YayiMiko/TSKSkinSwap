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
    param([switch]$ReplaceDifferentSignature)

    $backupRoot = "/sdcard/Download/TskSkinSwap-package-migration-$package"
    $packageFiles = "/sdcard/Android/data/$package/files"
    if ($ReplaceDifferentSignature) {
        $sourceReady = & $adbExe shell "if [ -d '$packageFiles' ]; then echo READY; fi"
        $backupReady = & $adbExe shell "if [ -d '$backupRoot' ]; then echo READY; fi"
        if ($sourceReady -eq 'READY' -and $backupReady -eq 'READY') {
            throw "Both the live data and a migration backup exist. Nothing was removed. Check $backupRoot before retrying."
        }
        if ($sourceReady -eq 'READY') {
            Write-Host 'Moving the existing game data to a temporary safe location on the phone...'
            & $adbExe shell "mkdir -p '/sdcard/Download'; mv '$packageFiles' '$backupRoot'" | Out-Null
            if ($LASTEXITCODE -ne 0) {
                throw 'Unable to preserve the existing Android game data before replacing the signed app.'
            }
        }
        & $adbExe uninstall $package | Out-Null
        if ($LASTEXITCODE -ne 0) {
            & $adbExe shell "mkdir -p '/sdcard/Android/data/$package'; if [ -d '$backupRoot' ]; then mv '$backupRoot' '$packageFiles'; fi" | Out-Null
            throw 'Android refused to remove the differently signed compatible app. Its external game data was restored.'
        }
    }

    $previousPreference = $ErrorActionPreference
    try {
        $ErrorActionPreference = 'Continue'
        $installArguments = if ($ReplaceDifferentSignature) {
            @('install', $patchedApk)
        } else {
            @('install', '-r', $patchedApk)
        }
        $output = @(& $adbExe @installArguments 2>&1)
        $exitCode = $LASTEXITCODE
    } finally {
        $ErrorActionPreference = $previousPreference
    }
    if ($exitCode -ne 0) {
        $reason = ($output | ForEach-Object { $_.ToString() }) -join [Environment]::NewLine
        if ($ReplaceDifferentSignature) {
            & $adbExe install $resolvedSourceApk | Out-Null
            $rollbackInstalled = $LASTEXITCODE -eq 0
            & $adbExe shell "mkdir -p '/sdcard/Android/data/$package'; rm -rf '$packageFiles'; if [ -d '$backupRoot' ]; then mv '$backupRoot' '$packageFiles'; fi" | Out-Null
            if ($rollbackInstalled) {
                throw "The patched APK could not be installed. The original compatible app and external game data were restored.`n$reason"
            }
            throw "The patched APK and automatic rollback both failed. The game-data backup remains at $backupRoot.`n$reason"
        }
        throw "ADB refused the patched APK. The existing app was not uninstalled.`n$reason"
    }
    $output | Write-Host
    if ($ReplaceDifferentSignature) {
        & $adbExe shell "mkdir -p '/sdcard/Android/data/$package'; rm -rf '$packageFiles'; if [ -d '$backupRoot' ]; then mv '$backupRoot' '$packageFiles'; fi" | Out-Null
        if ($LASTEXITCODE -ne 0) {
            throw "The patched APK was installed, but the game data could not be restored. It remains at $backupRoot."
        }
    }
    $markerRoot = "/sdcard/Android/data/$package/files/tskskinswap"
    & $adbExe shell "mkdir -p '$markerRoot'; touch '$markerRoot/$installerMarkerName'" | Out-Null
    if ($LASTEXITCODE -ne 0) {
        throw 'The patched APK was installed, but its installation marker could not be written.'
    }
    if ($ReplaceDifferentSignature -and
        $installedVersions.ContainsKey($legacyPackage) -and
        (Test-TskPackageInstalledByThisTool -Name $legacyPackage)) {
        Write-Host 'Removing the obsolete side-by-side test app...'
        & $adbExe uninstall $legacyPackage | Out-Null
        if ($LASTEXITCODE -ne 0) {
            Write-Warning 'The obsolete side-by-side test app could not be removed automatically.'
        }
    }
}

function Confirm-TskPhoneReadyForInstall {
    param([switch]$ReplaceDifferentSignature)
    if ($ReplaceDifferentSignature) {
        Write-TskAndroidUserMessage -Key 'readyForSignatureMigration' -Fallback @(
            '',
            '================ SIGNATURE MIGRATION REQUIRED ================',
            'Android cannot overwrite the installed app because its signature is different.',
            'The installer will move the large external game data to a safe location, replace the app, and move the data back.',
            'The 6 GB game data will not be downloaded again, but private app settings may be reset.',
            'Type YES and press Enter to continue, or close this window to cancel.',
            '================================================================'
        )
        $confirmation = Read-Host
        if ($confirmation -cne 'YES') {
            throw 'Signature migration was cancelled. No application or game data was changed.'
        }
    } else {
        Write-TskAndroidUserMessage -Key 'readyForFinalInstall' -Fallback @(
            '',
            '================ ACTION REQUIRED ON YOUR PHONE ================',
            'The resources are ready. Unlock the phone and keep the screen on.',
            'The phone may ask for permission to install through USB. Allow it.',
            'When the phone is ready, return to this window and press Enter.',
            '================================================================'
        )
        [void](Read-Host)
    }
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

if (-not $DryRun) {
    if ($SourceApk) {
        if ($installedVersions.Count -eq 0) {
            throw 'A source APK can only be supplied when a supported Android package is already installed.'
        }
        $resolvedSourceApk = $resolvedSourceApkArgument
        $package = if ($installedVersions.ContainsKey($legacyPackage)) { $legacyPackage } else { $currentPackage }
        $targetPackageVersion = [string]$installedVersions[$package]
    } else {
        $preferredPackage = if ($installedVersions.ContainsKey($currentPackage)) {
            $currentPackage
        } elseif ($installedVersions.ContainsKey($legacyPackage)) {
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
    $requiresSignatureMigration = $packageWasInstalled -and
        $package -eq $currentPackage -and
        -not (Test-TskPackageInstalledByThisTool -Name $currentPackage)

    if (-not $packageWasInstalled -or
        [version]$targetPackageVersion -gt [version]$installedPackageVersion) {
        Confirm-TskPhoneReadyForInstall -ReplaceDifferentSignature:$requiresSignatureMigration
        Install-TskPatchedApk -ReplaceDifferentSignature:$requiresSignatureMigration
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
    $package = if ($installedVersions.ContainsKey($currentPackage)) {
        $currentPackage
    } elseif ($installedVersions.ContainsKey($legacyPackage)) {
        $legacyPackage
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

Confirm-TskPhoneReadyForInstall -ReplaceDifferentSignature:$requiresSignatureMigration
Install-TskPatchedApk -ReplaceDifferentSignature:$requiresSignatureMigration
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
