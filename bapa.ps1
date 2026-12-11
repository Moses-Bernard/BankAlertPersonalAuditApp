#requires -Version 5.1
<#
.SYNOPSIS
    BAPA development automation: setup, check, test, build.

.DESCRIPTION
    Android Studio Koala 2024.1.1
    AGP 8.5.2 / Gradle 8.7 / JDK 17 or newer

    Modes:
        Setup  - Configure Java and Android SDK environment.
        Check  - Validate project files and Gradle configuration.
        Test   - Run Debug or Release unit tests.
        Build  - Assemble Debug or Release APK.
        All    - Check -> Test -> Build.
#>

[CmdletBinding()]
param(
    [ValidateSet('Setup', 'Check', 'Test', 'Build', 'All')]
    [string]$Mode = 'All',

    [ValidateSet('Debug', 'Release')]
    [string]$Configuration = 'Debug',

    [string]$ProjectRoot = $PSScriptRoot,

    [switch]$CleanTest
)

$ErrorActionPreference = 'Stop'
$script:SetupReady = $false

if (-not $ProjectRoot) {
    $ProjectRoot = (Get-Location).Path
}

$ProjectRoot = [System.IO.Path]::GetFullPath($ProjectRoot)

# ---------------------------------------------------------------------------
# Output helpers
# ---------------------------------------------------------------------------

function Write-Step([string]$Message) {
    Write-Host "`n==> $Message" -ForegroundColor Cyan
}

function Write-Ok([string]$Message) {
    Write-Host "  [OK]   $Message" -ForegroundColor Green
}

function Write-Warn([string]$Message) {
    Write-Host "  [WARN] $Message" -ForegroundColor Yellow
}

function Write-Fail([string]$Message) {
    Write-Host "  [FAIL] $Message" -ForegroundColor Red
}

# ---------------------------------------------------------------------------
# Native command runner
# ---------------------------------------------------------------------------

function Invoke-Native(
    [string]$Exe,
    [string[]]$Arguments
) {
    $prevEap = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'

    try {
        $output = & $Exe @Arguments 2>&1
        $code = $LASTEXITCODE
    }
    finally {
        $ErrorActionPreference = $prevEap
    }

    return @{
        Output   = $output
        ExitCode = $code
    }
}

# ---------------------------------------------------------------------------
# Java detection
# ---------------------------------------------------------------------------

function Get-JavaMajorVersion([string]$JavaHome) {

    $javaExe = Join-Path $JavaHome 'bin\java.exe'

    if (-not (Test-Path $javaExe)) {
        return 0
    }

    $result = Invoke-Native $javaExe @('-version')

    $raw = ($result.Output | Out-String)

    if ($raw -match 'version "(\d+)(?:\.(\d+))?') {
        $major = [int]$Matches[1]

        if ($major -eq 1) {
            $major = [int]$Matches[2]
        }

        return $major
    }

    return 0
}

function Resolve-Java {

    $candidates = @()

    if ($env:JAVA_HOME) {
        $candidates += $env:JAVA_HOME
    }

    $candidates += @(
        "$env:ProgramFiles\Java\jdk-21",
        "$env:ProgramFiles\Java\jdk-17",
        "$env:ProgramFiles\Android\Android Studio\jbr",
        "${env:ProgramFiles(x86)}\Android\Android Studio\jbr",
        "$env:LOCALAPPDATA\Programs\Android Studio\jbr"
    )

    $candidates = @(
        $candidates |
        Where-Object {
            $_ -and (Test-Path "$_\bin\java.exe")
        } |
        Select-Object -Unique
    )

    foreach ($candidate in $candidates) {

        $major = Get-JavaMajorVersion $candidate

        if ($major -ge 17) {

            if ($env:JAVA_HOME -ne $candidate) {
                $env:JAVA_HOME = $candidate
                Write-Warn "Using compatible JDK $major for this session: $candidate"
            }

            Write-Ok "Java $major detected: $candidate"
            return $candidate
        }
    }

    Write-Fail "No compatible JDK found. JDK 17 or newer is required."

    return $null
}

# ---------------------------------------------------------------------------
# Android SDK detection
# ---------------------------------------------------------------------------

function Resolve-AndroidSdk {

    if ($env:ANDROID_HOME -and (Test-Path $env:ANDROID_HOME)) {
        return $env:ANDROID_HOME
    }

    if ($env:ANDROID_SDK_ROOT -and (Test-Path $env:ANDROID_SDK_ROOT)) {
        return $env:ANDROID_SDK_ROOT
    }

    $defaultSdk = "$env:LOCALAPPDATA\Android\Sdk"

    if (Test-Path $defaultSdk) {
        return $defaultSdk
    }

    return $null
}

# ---------------------------------------------------------------------------
# Setup mode
# ---------------------------------------------------------------------------

function Start-Setup {

    Write-Step "BAPA environment setup"

    $java = Resolve-Java

    if (-not $java) {
        Write-Fail "Java setup incomplete."
        return $false
    }

    $sdk = Resolve-AndroidSdk

    if (-not $sdk) {
        Write-Fail "Android SDK not found. Install it or configure ANDROID_HOME."
        return $false
    }

    $env:ANDROID_HOME = $sdk
    $env:ANDROID_SDK_ROOT = $sdk

    Write-Ok "Android SDK found: $sdk"

    # Write local.properties only when this is an Android project.
    $settingsFile = Join-Path $ProjectRoot 'settings.gradle.kts'
    $appGradle = Join-Path $ProjectRoot 'app\build.gradle.kts'

    if ((Test-Path $settingsFile) -or (Test-Path $appGradle)) {

        $localProps = Join-Path $ProjectRoot 'local.properties'
        $sdkPath = $sdk -replace '\\', '/'

        "sdk.dir=$sdkPath" |
            Set-Content -Path $localProps -Encoding ASCII

        Write-Ok "local.properties configured."
    }
    else {
        Write-Warn "Android project not detected yet. local.properties will be created after project creation."
    }

    # SDK license check
    $sdkManager = Join-Path $sdk 'cmdline-tools\latest\bin\sdkmanager.bat'

    if (Test-Path $sdkManager) {

        Write-Step "Checking SDK licenses"

        $licenseResult = Invoke-Native $sdkManager @('--licenses')

        if ($licenseResult.ExitCode -eq 0) {
            Write-Ok "SDK license check completed."
        }
        else {
            Write-Warn "SDK license check returned exit code $($licenseResult.ExitCode)."
            Write-Warn "Open Android Studio SDK Manager to review licenses."
        }
    }
    else {
        Write-Warn "sdkmanager not found. Check Android SDK Command-line Tools installation."
    }

    $script:SetupReady = $true

    Write-Ok "Environment setup completed."

    return $true
}

# ---------------------------------------------------------------------------
# Gradle wrapper validation
# ---------------------------------------------------------------------------

function Test-GradleWrapper {

    Write-Step "Verifying Gradle wrapper"

    $required = @(
        'gradlew.bat',
        'gradle\wrapper\gradle-wrapper.jar',
        'gradle\wrapper\gradle-wrapper.properties'
    )

    $missing = @()

    foreach ($file in $required) {

        $path = Join-Path $ProjectRoot $file

        if (Test-Path $path) {
            Write-Ok $file
        }
        else {
            Write-Fail "$file is missing."
            $missing += $file
        }
    }

    if ($missing.Count -gt 0) {
        throw "Gradle wrapper is incomplete. Create the Android project in Android Studio first."
    }
}

# ---------------------------------------------------------------------------
# Gradle task runner
# ---------------------------------------------------------------------------

function Invoke-Gradle([string[]]$Tasks) {

    $wrapper = Join-Path $ProjectRoot 'gradlew.bat'

    if (-not (Test-Path $wrapper)) {
        throw "Gradle wrapper not found: $wrapper"
    }

    Push-Location $ProjectRoot

    try {

        Write-Host "  gradlew $($Tasks -join ' ')" -ForegroundColor DarkGray

        $result = Invoke-Native $wrapper $Tasks

        if ($result.Output) {
            $result.Output | ForEach-Object {
                Write-Host $_
            }
        }

        if ($result.ExitCode -ne 0) {
            throw "Gradle failed with exit code $($result.ExitCode)."
        }
    }
    finally {
        Pop-Location
    }
}

# ---------------------------------------------------------------------------
# Check mode
# ---------------------------------------------------------------------------

function Start-Check {

    Write-Step "BAPA project validation"

    if (-not (Start-Setup)) {
        throw "Environment setup failed."
    }

    # Confirm Android project structure.
    $requiredProjectFiles = @(
        'settings.gradle.kts',
        'build.gradle.kts',
        'app\build.gradle.kts'
    )

    foreach ($file in $requiredProjectFiles) {

        if (-not (Test-Path (Join-Path $ProjectRoot $file))) {
            throw "Required project file missing: $file"
        }

        Write-Ok $file
    }

    Test-GradleWrapper

    Write-Step "Gradle configuration check"

    Invoke-Gradle @('help', '--quiet')

    Write-Ok "Gradle configuration is valid."

    Write-Step "SDK configuration"

    $appGradle = Join-Path $ProjectRoot 'app\build.gradle.kts'
    $content = Get-Content $appGradle -Raw

    foreach ($pattern in @('compileSdk', 'minSdk', 'targetSdk')) {

        if ($content -match "(?m)^\s*$pattern\s*=\s*(\d+)") {
            Write-Ok "$pattern = $($Matches[1])"
        }
        else {
            Write-Warn "$pattern not found using simple numeric assignment detection."
        }
    }

    Write-Ok "Project check completed."
}

# ---------------------------------------------------------------------------
# Test mode
# ---------------------------------------------------------------------------

function Start-Test {
    Write-Step "Running unit tests ($Configuration)"
    Test-GradleWrapper

    $task = "test${Configuration}UnitTest"
    $resultsDir = Join-Path $ProjectRoot "app\build\test-results\$task"
    $htmlReport = Join-Path $ProjectRoot "app\build\reports\tests\$task\index.html"

    # Remove previous results so stale reports cannot satisfy verification.
    if (Test-Path -LiteralPath $resultsDir) {
        Remove-Item -LiteralPath $resultsDir -Recurse -Force
    }
    $argsList = @(":app:$task", '--no-build-cache')
    if ($CleanTest) {
        $argsList = @('clean', ":app:$task", '--rerun-tasks', '--no-build-cache')
    }
    $timer = [System.Diagnostics.Stopwatch]::StartNew()
    $gradleError = $null
    try {
        Invoke-Gradle $argsList
    }
    catch {
        $gradleError = $_.Exception.Message
    }
    finally {
        $timer.Stop()
    }

    Write-Step "Unit test verification"
    $expected = @{
        'com.bapa.data.repository.BankAccountRepositoryImplTest' = 17
        'com.bapa.data.repository.BankRepositoryImplTest' = 9
        'com.bapa.data.repository.TransactionRepositoryImplTest' = 19
        'com.bapa.data.sms.SmsProcessingTest' = 10
        'com.bapa.domain.audit.AuditEngineTest' = 14
        'com.bapa.domain.expenses.ExpensesAdvisorTest' = 23
        'com.bapa.domain.usecase.AddTransactionUseCaseTest' = 5
        'com.bapa.domain.usecase.BankAccountUseCasesTest' = 13
        'com.bapa.domain.usecase.BankUseCasesTest' = 9
        'com.bapa.domain.usecase.DeleteTransactionUseCaseTest' = 10
        'com.bapa.domain.usecase.GetTransactionSummaryUseCaseTest' = 7
        'com.bapa.domain.usecase.UpdateTransactionUseCaseTest' = 10
        'com.bapa.ExampleUnitTest' = 1
        'com.bapa.data.sms.integration.SmsEvidenceIdentityTest' = 5
        'com.bapa.domain.audit.BalanceTimelineTest' = 4
        'com.bapa.domain.automation.AutomationPolicyTest' = 8
        'com.bapa.domain.audit.FindingLifecycleTest' = 6
        'com.bapa.domain.audit.ContinuousBalanceTest' = 6
        'com.bapa.domain.audit.ResolutionProofTest' = 6
        'com.bapa.domain.model.AccountEditPolicyTest' = 4
    }
    $reports = @(Get-ChildItem -LiteralPath $resultsDir -Filter 'TEST-*.xml' -File -ErrorAction SilentlyContinue)
    if ($reports.Count -eq 0) {
        throw "No fresh unit test reports found. Gradle result: $gradleError"
    }

    $rows = @(foreach ($file in $reports) {
        [xml]$report = Get-Content -LiteralPath $file.FullName -Raw
        $suite = $report.testsuite
        if (-not $suite -or -not $suite.name) {
            throw "Invalid test report: $($file.Name)"
        }
        foreach ($field in @('tests','failures','errors','skipped')) {
            if ([string]$suite.GetAttribute($field) -notmatch '^\d+$') {
                throw "Missing or invalid $field in $($file.Name)"
            }
        }
        $count = [int]$suite.tests
        $failures = [int]$suite.failures
        $errors = [int]$suite.errors
        $skipped = [int]$suite.skipped
        $passed = $count - $failures - $errors - $skipped
        if ($passed -lt 0) { throw "Inconsistent test report: $($file.Name)" }
        [PSCustomObject]@{
            TestClass = [string]$suite.name
            Tests = $count
            Passed = $passed
            Failures = $failures
            Errors = $errors
            Skipped = $skipped
        }
    })
    $rows | Sort-Object TestClass | Format-Table -AutoSize | Out-Host
    $totals = @{}
    foreach ($field in @('Tests','Passed','Failures','Errors','Skipped')) {
        $totals[$field] = ($rows | Measure-Object -Property $field -Sum).Sum
        Write-Host "${field}: $($totals[$field])"
    }
    Write-Host "Gradle elapsed: $($timer.Elapsed.ToString())"
    if (Test-Path -LiteralPath $htmlReport) {
        Write-Host "HTML report: $htmlReport"
    }

    $problems = @()
    foreach ($name in ($expected.Keys | Sort-Object)) {
        $matchesForClass = @($rows | Where-Object { $_.TestClass -ceq $name })
        $actual = 0
        if ($matchesForClass.Count -gt 0) {
            $actual = ($matchesForClass | Measure-Object -Property Passed -Sum).Sum
        }
        if ($actual -lt $expected[$name]) {
            $problems += "$name : expected at least $($expected[$name]) passing tests; found $actual"
        }
    }
    if ($totals.Tests -eq 0) { $problems += 'No tests executed.' }
    if ($totals.Failures -gt 0 -or $totals.Errors -gt 0 -or $totals.Skipped -gt 0) {
        $problems += 'Failed, errored or skipped tests detected.'
    }
    if ($gradleError) { $problems += $gradleError }
    if ($problems.Count -gt 0) {
        foreach ($problem in $problems) { Write-Fail $problem }
        throw "Unit test verification failed."
    }
    Write-Ok "Regression baseline verified: 186 passing tests across 20 required classes."
    Write-Ok "$($totals.Passed) unit tests passed."
}

# ---------------------------------------------------------------------------
# Build mode
# ---------------------------------------------------------------------------

function Start-Build {

    Write-Step "Building APK ($Configuration)"

    Test-GradleWrapper

    Invoke-Gradle @("assemble$Configuration")

    $apkDirectory = Join-Path $ProjectRoot "app\build\outputs\apk\$($Configuration.ToLower())"

    $apk = Get-ChildItem `
        -Path $apkDirectory `
        -Filter '*.apk' `
        -Recurse `
        -ErrorAction SilentlyContinue |
        Sort-Object LastWriteTime -Descending |
        Select-Object -First 1

    if ($apk) {
        Write-Ok "APK built: $($apk.FullName)"
    }
    else {
        Write-Warn "Build completed, but APK was not found in the expected directory."
    }
}

# ---------------------------------------------------------------------------
# Main
# ---------------------------------------------------------------------------

try {

    Write-Step "BAPA tooling"
    Write-Host "Mode: $Mode"
    Write-Host "Configuration: $Configuration"
    Write-Host "Root: $ProjectRoot"

    switch ($Mode) {

        'Setup' {
            if (-not (Start-Setup)) {
                throw "Setup failed."
            }
        }

        'Check' {
            Start-Check
        }

        'Test' {
            if (-not (Start-Setup)) {
                throw "Environment setup failed."
            }
            Start-Test
        }

        'Build' {
            if (-not (Start-Setup)) {
                throw "Environment setup failed."
            }
            Start-Build
        }

        'All' {
            Start-Check
            Start-Test
            Start-Build
        }
    }

    Write-Host "`nBAPA operation completed successfully." -ForegroundColor Green
    exit 0
}
catch {

    Write-Fail $_.Exception.Message
    Write-Host "`nBAPA operation failed." -ForegroundColor Red
    exit 1
}

