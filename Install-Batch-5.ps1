#requires -Version 5.1
$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
$db = Join-Path $root 'app\src\main\java\com\bapa\core\database\BapaDatabase.kt'
$provider = Join-Path $root 'app\src\main\java\com\bapa\core\database\DatabaseProvider.kt'
$tool = Join-Path $root 'bapa.ps1'
foreach ($path in @($db,$provider,$tool)) {
    if (-not (Test-Path -LiteralPath $path)) { throw "Missing $path" }
}
$d = Get-Content -LiteralPath $db -Raw
$p = Get-Content -LiteralPath $provider -Raw
$t = Get-Content -LiteralPath $tool -Raw
if ($d -notmatch 'version\s*=\s*3\b' -or $d -notmatch 'TransactionEntity::class' -or
    $d -notmatch 'abstract\s+fun\s+transactionDao\(\)\s*:\s*TransactionDao' -or
    $p -notmatch '\.addMigrations\(\s*MIGRATION_1_2\s*,\s*MIGRATION_2_3\s*\)' -or
    $t -notmatch "'com\.bapa\.ExampleUnitTest'\s*=\s*1") {
    throw 'Unexpected source version. No existing files modified.'
}
if ($d -match 'SmsEvidence' -or $p -match 'MIGRATION_3_4' -or $t -match 'SmsEvidenceIdentityTest') {
    throw 'Batch already applied or partially applied.'
}
$d = $d -replace '(?m)^package com\.bapa\.core\.database\s*', "package com.bapa.core.database`r`n`r`nimport com.bapa.data.local.entity.SmsEvidenceEntity`r`nimport com.bapa.data.local.dao.SmsEvidenceDao`r`n"
$d = $d -replace 'version\s*=\s*3\b','version = 4'
$d = $d -replace 'TransactionEntity::class','TransactionEntity::class, SmsEvidenceEntity::class'
$d = $d -replace '(abstract\s+fun\s+transactionDao\(\)\s*:\s*TransactionDao)', "`$1`r`n    abstract fun smsEvidenceDao(): SmsEvidenceDao"
$p = $p -replace '\.addMigrations\(\s*MIGRATION_1_2\s*,\s*MIGRATION_2_3\s*\)', '.addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)'
$t = $t -replace "('com\.bapa\.ExampleUnitTest'\s*=\s*1)", "`$1`r`n        'com.bapa.data.sms.integration.SmsEvidenceIdentityTest' = 5"
$t = $t.Replace('147 passing tests across 13 required classes','152 passing tests across 14 required classes')
$backup = Join-Path $root ('batch5-backup-' + (Get-Date -Format 'yyyyMMdd-HHmmss'))
New-Item -ItemType Directory -Path $backup | Out-Null
foreach ($path in @($db,$provider,$tool)) { Copy-Item -LiteralPath $path -Destination $backup }
$utf8 = New-Object System.Text.UTF8Encoding($false)
[IO.File]::WriteAllText($db,$d,$utf8)
[IO.File]::WriteAllText($provider,$p,$utf8)
[IO.File]::WriteAllText($tool,$t,(New-Object System.Text.UTF8Encoding($true)))
Write-Host "Batch 5 source patches applied. Backups: $backup"
