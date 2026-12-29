# PowerShell 5.1 / 7+ Compatible Script
# Exports all codebase and configs for Third-Party AI Review & Audit
param (
    [string]$OutputFile = "AI_CODEBASE_REVIEW_EXPORT.md",
    [bool]$IncludeTests = $true,
    [bool]$IncludeDocs = $true
)

$ErrorActionPreference = "Stop"
$ProgressPreference = "SilentlyContinue"

$ScriptDir = Split-Path -Parent $MyInvocation.MyCommand.Definition
$ProjectRoot = (Resolve-Path (Join-Path $ScriptDir "..")).Path
$OutputPath = Join-Path $ProjectRoot $OutputFile
$PromptPath = Join-Path $ScriptDir "review_prompt.md"

Write-Host "==========================================================" -ForegroundColor Cyan
Write-Host "  BastionTerm - Codebase Export for AI Review" -ForegroundColor Cyan
Write-Host "==========================================================" -ForegroundColor Cyan
Write-Host "Project Root: $ProjectRoot"
Write-Host "Output Target: $OutputPath"

$ExcludeDirRegex = '[\\/](build|\.gradle|\.git|\.idea|\.kotlin|gradle[\\/]wrapper|scripts|keystore|docs)[\\/]'

$ExcludeExtensions = @(
    '.png', '.jpg', '.jpeg', '.webp', '.gif', '.ico',
    '.jar', '.aar', '.so', '.zip', '.tar', '.gz',
    '.keystore', '.jks', '.bin', '.exe', '.bat', '.cmd'
)

$ExcludeFileNames = @(
    'gradlew', 'gradlew.bat', 'local.properties', $OutputFile, 'AI_CODEBASE_REVIEW_EXPORT.zip'
)

$LanguageMap = @{
    '.kt'         = 'kotlin'
    '.kts'        = 'kotlin'
    '.java'       = 'java'
    '.xml'        = 'xml'
    '.toml'       = 'toml'
    '.pro'        = 'pro'
    '.properties' = 'properties'
    '.md'         = 'markdown'
    '.json'       = 'json'
    '.txt'        = 'text'
    '.sh'         = 'bash'
    '.ps1'        = 'powershell'
    '.yml'        = 'yaml'
    '.yaml'       = 'yaml'
    '.gitignore'  = 'gitignore'
}

$AllFiles = Get-ChildItem -Path $ProjectRoot -Recurse -File | Where-Object {
    $fullName = $_.FullName
    $ext = $_.Extension.ToLower()
    $name = $_.Name

    if ($fullName -match $ExcludeDirRegex) { return $false }
    if ($ExcludeExtensions -contains $ext) { return $false }
    if ($ExcludeFileNames -contains $name) { return $false }
    
    if (-not $IncludeTests -and ($fullName -match '\\src\\test\\' -or $fullName -match 'Test\.kt$')) {
        return $false
    }
    
    if (-not $IncludeDocs -and $ext -eq '.md') {
        return $false
    }

    return $true
}

$SortedFiles = $AllFiles | Sort-Object {
    $rel = $_.FullName.Substring($ProjectRoot.Length + 1)
    if ($rel -notmatch '\\') { return "000_$rel" }
    return $rel
}

$TotalFilesCount = $SortedFiles.Count
$TotalBytes = ($SortedFiles | Measure-Object -Property Length -Sum).Sum

Write-Host "Scanned $TotalFilesCount source/config files. Total size: $([math]::Round($TotalBytes / 1KB, 2)) KB" -ForegroundColor Green

$sb = New-Object System.Text.StringBuilder

# Header
[void]$sb.AppendLine('# BastionTerm - Codebase Full Export for AI Review & Audit')
[void]$sb.AppendLine('')
[void]$sb.AppendLine('> **Description**: Automated codebase and architectural specification aggregation for the **BastionTerm** project.')
[void]$sb.AppendLine('> Export Date: ' + (Get-Date -Format 'yyyy-MM-dd HH:mm:ss') + ' | Total Files: ' + $TotalFilesCount + ' | Raw Code Size: ' + [math]::Round($TotalBytes / 1KB, 2) + ' KB')
[void]$sb.AppendLine('')
[void]$sb.AppendLine('---')
[void]$sb.AppendLine('')

# Section 1: AI Prompt
if (Test-Path $PromptPath) {
    $promptText = [System.IO.File]::ReadAllText($PromptPath, [System.Text.Encoding]::UTF8)
    [void]$sb.AppendLine($promptText)
    [void]$sb.AppendLine('')
    [void]$sb.AppendLine('---')
    [void]$sb.AppendLine('')
}

# Section 2: Architecture & Modules
[void]$sb.AppendLine('## [2] Project Architecture & Modules')
[void]$sb.AppendLine('')
[void]$sb.AppendLine('- **Target Runtime**: JDK 25 | Gradle 9.9.2 | AGP 9.5.2 | MinSdk 36 / TargetSdk 36 / CompileSdk 37 (`37.1` Minor) (Android 16+ Baseline)')
[void]$sb.AppendLine('- **Architecture Pattern**: Jetpack Compose (Material 3) + Hilt 2.60.1 DI + Clean Architecture (@HiltViewModel + UseCases + Flow)')
[void]$sb.AppendLine('- **Module Breakdown (13 Modules)**:')
[void]$sb.AppendLine('  - `:app`: BastionTermApplication (@HiltAndroidApp + ProcessLifecycleOwner AppLock observer), MainActivity (FragmentActivity + BiometricPrompt + AppLockOverlay + Async DB Recovery + HostKey/Serial Picker + >=840dp Dual-Pane Layout), TerminalSessionService (specialUse Keep-Alive + Network Roaming callback)')
[void]$sb.AppendLine('  - `:core:model`: Pure Kotlin domain models including Phase4Models (SerialConfig, TelnetConfig, MoshConfig, UsbSerialDeviceDescriptor, TerminalTransportTelemetry)')
[void]$sb.AppendLine('  - `:core:domain`: Pure JVM Clean Architecture layer (Repository & SerialPortGateway interfaces, DomainStates, UseCases with javax.inject)')
[void]$sb.AppendLine('  - `:core:data`: Android Hilt data layer, EncryptedDatabaseCoordinator, AndroidUsbSerialGateway (usb-serial-for-android:3.12.0 + Android 16 explicit PendingIntent), Settings/AppLock/VaultSync/Font/Crypto implementations')
[void]$sb.AppendLine('  - `:core:designsystem`: Material Design 3 design system, TerminalColorSchemes, TerminalFontRepository, WindowLayoutMetrics (>=840dp breakpoint), TerminalRttHudPill, BiometricPromptGateway, WCAG 2.1 AA >= 4.5:1 contrast guardrail')
[void]$sb.AppendLine('  - `:core:common`: Utility functions, Coroutine Dispatcher qualifiers, MonotonicClock, Resource wrapper, SecurityUtils')
[void]$sb.AppendLine('  - `:core:database`: Room 2.8.5 (Schema v1) database, entities, DAOs, SQLCipher 4.20.0 Raw Key & online PBKDF2 rekey migrator')
[void]$sb.AppendLine('  - `:core:network`: Multi-protocol TerminalTransport (mwiede/jsch SSH2/SFTP/ProxyJump/PortForward, pure-Kotlin Mosh SSP AES-128-OCB3 + UDP roaming + bounded zlib + predictor, RFC Telnet/TLS, Serial, Local Shell) & Consumer ProGuard rules')
[void]$sb.AppendLine('  - `:core:security`: Ed25519/ECDSA/RSA PBES2 encrypted key generation & parsing (KeyGeneratorHelper), SecureVaultPacker (Argon2id + AEAD .btvault), Consumer ProGuard rules')
[void]$sb.AppendLine('  - `:core:terminal-emulator`: ANSI/VT100 escape sequence emulator, circular screen buffer')
[void]$sb.AppendLine('  - `:feature:hosts`: Host asset management (@HiltViewModel UDF), group trees, highlight rules, credential vault, port forward rule tab, biometric secret reveal gating, batch editor')
[void]$sb.AppendLine('  - `:feature:terminal`: Terminal UI (@HiltViewModel UDF), multi-tab bar, extra keys bar, session drawer, SftpFileManagerDialog, TerminalPortForwardSheet')
[void]$sb.AppendLine('  - `:feature:sync-share`: E2EE sync vault (.btvault), compatible XML session importer')
[void]$sb.AppendLine('')
[void]$sb.AppendLine('---')
[void]$sb.AppendLine('')

# Section 3: Table of Contents
[void]$sb.AppendLine('## [3] Codebase Index (Table of Contents)')
[void]$sb.AppendLine('')
[void]$sb.AppendLine('| # | Relative File Path | Size (Bytes) | Language |')
[void]$sb.AppendLine('| :--- | :--- | :--- | :--- |')

$index = 1
foreach ($file in $SortedFiles) {
    $rel = $file.FullName.Substring($ProjectRoot.Length + 1).Replace('\', '/')
    $ext = $file.Extension.ToLower()
    $lang = if ($LanguageMap.ContainsKey($ext)) { $LanguageMap[$ext] } else { 'text' }
    $anchor = $rel.ToLower() -replace '[^a-z0-9_\-]', '-'
    [void]$sb.AppendLine('| ' + $index + ' | [' + $rel + '](#' + $anchor + ') | ' + $file.Length + ' | ' + $lang + ' |')
    $index++
}

[void]$sb.AppendLine('')
[void]$sb.AppendLine('---')
[void]$sb.AppendLine('')

# Section 4: Full Source Code Contents
[void]$sb.AppendLine('## [4] Full Source Code & Configuration Files')
[void]$sb.AppendLine('')

$fileCounter = 1
foreach ($file in $SortedFiles) {
    $rel = $file.FullName.Substring($ProjectRoot.Length + 1).Replace('\', '/')
    $ext = $file.Extension.ToLower()
    $lang = if ($LanguageMap.ContainsKey($ext)) { $LanguageMap[$ext] } else { 'text' }
    $anchor = $rel.ToLower() -replace '[^a-z0-9_\-]', '-'

    [void]$sb.AppendLine('<a id="' + $anchor + '"></a>')
    [void]$sb.AppendLine('### File [' + $fileCounter + '/' + $TotalFilesCount + ']: `' + $rel + '`')
    [void]$sb.AppendLine('')
    [void]$sb.AppendLine('- **Path**: `' + $rel + '`')
    [void]$sb.AppendLine('- **Size**: ' + $file.Length + ' bytes')
    [void]$sb.AppendLine('- **Language**: ' + $lang)
    [void]$sb.AppendLine('')
    [void]$sb.AppendLine('```' + $lang)

    try {
        $content = [System.IO.File]::ReadAllText($file.FullName, [System.Text.Encoding]::UTF8)
        
        if ($file.Name -eq 'local.properties') {
            $content = "# Android SDK Local Properties`nsdk.dir=<LOCAL_ANDROID_SDK_PATH>"
        }
        
        $sanitizedContent = $content.Replace('```', '` ` `')
        [void]$sb.AppendLine($sanitizedContent)
    }
    catch {
        [void]$sb.AppendLine('// Error reading file: ' + $_.Exception.Message)
    }

    [void]$sb.AppendLine('```')
    [void]$sb.AppendLine('')
    [void]$sb.AppendLine('[Back to Top Index](#3-codebase-index-table-of-contents)')
    [void]$sb.AppendLine('')
    [void]$sb.AppendLine('---')
    [void]$sb.AppendLine('')

    $fileCounter++
}

# Write Output File (UTF-8 without BOM)
$Utf8NoBom = New-Object System.Text.UTF8Encoding $false
[System.IO.File]::WriteAllText($OutputPath, $sb.ToString(), $Utf8NoBom)

$ExportedFileInfo = Get-Item $OutputPath
$ExportedSizeMB = [math]::Round($ExportedFileInfo.Length / 1MB, 2)
$ExportedSizeKB = [math]::Round($ExportedFileInfo.Length / 1KB, 2)

Write-Host ""
Write-Host "==========================================================" -ForegroundColor Green
Write-Host "Export completed successfully!" -ForegroundColor Green
Write-Host "Markdown File : $OutputPath ($ExportedSizeMB MB / $ExportedSizeKB KB)" -ForegroundColor Yellow
Write-Host "Total Files   : $TotalFilesCount" -ForegroundColor Yellow
Write-Host "==========================================================" -ForegroundColor Green
