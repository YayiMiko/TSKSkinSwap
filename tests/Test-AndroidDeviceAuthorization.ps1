$ErrorActionPreference = 'Stop'
$repositoryRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$testRoot = Join-Path ([IO.Path]::GetTempPath()) "TskSkinSwap-adb-$([Guid]::NewGuid().ToString('N'))"

try {
    . (Join-Path $repositoryRoot 'Android-Tools.ps1')

    $waitingMessage = @(Get-TskAndroidUserMessage `
        -Key 'waitingMissing' `
        -Fallback @('fallback')) -join "`n"
    $actionPhrase = -join (@(0x73B0, 0x5728, 0x8BF7, 0x64CD, 0x4F5C, 0x624B, 0x673A) |
        ForEach-Object { [char]$_ })
    $continuePhrase = -join (@(0x81EA, 0x52A8, 0x7EE7, 0x7EED) |
        ForEach-Object { [char]$_ })
    if ($waitingMessage -notmatch [regex]::Escape($actionPhrase) -or
        $waitingMessage -notmatch [regex]::Escape($continuePhrase)) {
        throw 'The Chinese phone-action prompt is missing or unclear.'
    }
    foreach ($messageKey in @(
        'readyForFinalInstall',
        'readyForSignatureMigration',
        'compatibleAppUpdated',
        'installationCompleted'
    )) {
        $message = @(Get-TskAndroidUserMessage -Key $messageKey -Fallback @('fallback')) -join "`n"
        if ($message -eq 'fallback' -or $message -notmatch 'Enter|BAT|MOD|YES') {
            throw "The Chinese Android workflow message is incomplete: $messageKey"
        }
    }
    $missingPromptMessage = @(Get-TskAndroidUserMessage `
        -Key 'authorizationPromptMissing' `
        -Fallback @('fallback')) -join "`n"
    $revokePhrase = -join (@(0x64A4, 0x9500, 0x20, 0x55, 0x53, 0x42, 0x20, 0x8C03, 0x8BD5, 0x6388, 0x6743) |
        ForEach-Object { [char]$_ })
    if ($missingPromptMessage -eq 'fallback' -or
        $missingPromptMessage -notmatch [regex]::Escape($revokePhrase)) {
        throw 'The missing USB authorization prompt recovery steps are incomplete.'
    }

    $parsed = @(ConvertFrom-TskAdbDevicesOutput -Output @(
        'List of devices attached',
        'SERIAL-A unauthorized',
        'SERIAL-B device',
        '* daemon started successfully',
        ''
    ))
    if ($parsed.Count -ne 2 -or
        $parsed[0].Serial -ne 'SERIAL-A' -or
        $parsed[0].State -ne 'unauthorized' -or
        $parsed[1].Serial -ne 'SERIAL-B' -or
        $parsed[1].State -ne 'device') {
        throw 'ADB device output was parsed incorrectly.'
    }

    New-Item -ItemType Directory -Force -Path $testRoot | Out-Null
    $fakeAdb = Join-Path $testRoot 'adb.cmd'
    @(
        '@echo off',
        'if "%1"=="kill-server" (',
        '  echo kill-server>>"%~dp0adb-calls.txt"',
        '  exit /b 0',
        ')',
        'if "%1"=="start-server" (',
        '  echo start-server>>"%~dp0adb-calls.txt"',
        '  cd>"%~dp0adb-working-directory.txt"',
        '  exit /b 0',
        ')',
        'echo * daemon not running; starting now at tcp:5037 1>&2',
        'echo List of devices attached',
        'echo TEST-PHONE unauthorized',
        'echo.',
        'exit /b 0'
    ) | Set-Content -LiteralPath $fakeAdb -Encoding ASCII

    Start-TskAdbServer -AdbExe $fakeAdb
    $adbWorkingDirectory = Get-Content -Raw -LiteralPath (Join-Path $testRoot 'adb-working-directory.txt')
    $releaseRoot = [IO.Path]::GetFullPath($repositoryRoot).TrimEnd('\') + '\'
    if ([IO.Path]::GetFullPath($adbWorkingDirectory.Trim()).StartsWith(
        $releaseRoot,
        [StringComparison]::OrdinalIgnoreCase)) {
        throw 'ADB was started with the release folder as its working directory.'
    }
    Restart-TskAdbAuthorizationHandshake -AdbExe $fakeAdb
    $adbCalls = @(Get-Content -LiteralPath (Join-Path $testRoot 'adb-calls.txt'))
    if ($adbCalls[-2] -ne 'kill-server' -or $adbCalls[-1] -ne 'start-server') {
        throw 'ADB authorization recovery did not restart the daemon.'
    }

    $devices = @(Get-TskAdbDevices -AdbExe $fakeAdb)
    if ($devices.Count -ne 1 -or
        $devices[0].Serial -ne 'TEST-PHONE' -or
        $devices[0].State -ne 'unauthorized') {
        throw 'ADB stderr handling lost the unauthorized device state.'
    }

    $expectedUnauthorizedError = (Get-TskAndroidUserMessage `
        -Key 'errorUnauthorized' `
        -Fallback @('USB debugging was not authorized.')) -join ' '
    try {
        [void](Wait-TskAuthorizedAndroidDevice -AdbExe $fakeAdb -TimeoutSeconds 0)
        throw 'An unauthorized device was accepted.'
    } catch {
        if ($_.Exception.Message -ne $expectedUnauthorizedError) {
            throw
        }
    }

    $unicodeRoot = Join-Path $testRoot ([string][char]0x6D4B + [char]0x8BD5)
    $asciiRoot = Join-Path $testRoot 'ascii-temp'
    $asciiTemporary = New-TskAsciiTemporaryDirectory `
        -Prefix 'AndroidApkTest' `
        -CandidateRoot @($unicodeRoot, $asciiRoot)
    try {
        if ($asciiTemporary -match '[^\x00-\x7F]' -or
            -not $asciiTemporary.StartsWith($asciiRoot, [StringComparison]::OrdinalIgnoreCase) -or
            -not (Test-Path $asciiTemporary)) {
            throw 'An ASCII-only temporary directory was not selected.'
        }
    } finally {
        Remove-Item -LiteralPath $asciiTemporary -Recurse -Force -ErrorAction SilentlyContinue
    }

    foreach ($entryScript in @(
        'Apply-TskSkinSwap-Android.ps1',
        'Uninstall-TskSkinSwap-Android.ps1'
    )) {
        $content = Get-Content -Raw -Encoding UTF8 (Join-Path $repositoryRoot $entryScript)
        if ($content -match 'get-state' -or
            $content -notmatch 'Wait-TskAuthorizedAndroidDevice' -or
            $content -notmatch 'Set-TskAndroidWorkingDirectory') {
            throw "$entryScript does not use the shared Android setup helpers."
        }
    }
    $applyScript = Get-Content -Raw -Encoding UTF8 (Join-Path $repositoryRoot 'Apply-TskSkinSwap-Android.ps1')
    if ($applyScript -notmatch 'Confirm-TskPhoneReadyForInstall' -or
        $applyScript -notmatch 'Read-Host' -or
        $applyScript -notmatch "-Key 'installationCompleted'") {
        throw 'The Android installer does not pause for the phone or show its localized completion message.'
    }
    $applyBatch = Get-Content -Raw -Encoding ASCII (Join-Path $repositoryRoot 'Apply-TskSkinSwap-Android.bat')
    if ($applyBatch -match 'Installation completed|Compatible app update completed') {
        throw 'The BAT still prints an English result after the localized PowerShell message.'
    }
    $builder = Get-Content -Raw -Encoding UTF8 (Join-Path $repositoryRoot 'Build-TskSkinSwap-AndroidApk.ps1')
    if ($builder -match 'Join-Path \(\[IO\.Path\]::GetTempPath\(\)\)' -or
        $builder -notmatch 'New-TskAsciiTemporaryDirectory') {
        throw 'The Android APK builder does not use an ASCII-safe staging directory.'
    }
    $releaseBuilder = Get-Content -Raw -Encoding UTF8 (Join-Path $repositoryRoot 'Build-Android-Release.ps1')
    if ($releaseBuilder -notmatch 'Android-Messages\.zh-CN\.json') {
        throw 'The Android release package does not include the Chinese message file.'
    }

    Write-Host 'Android device authorization tests passed.'
} finally {
    if (Test-Path $testRoot) {
        Remove-Item -LiteralPath $testRoot -Recurse -Force -ErrorAction SilentlyContinue
    }
}
