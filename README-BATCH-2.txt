BAPA Batch 2: SMS parsing foundation
Extract into project root bapa_temp, not an individual package. All files are new.
Run: powershell -ExecutionPolicy Bypass -File .\bapa.ps1 -Mode Test
No Gradle, manifest or database changes.
GTBANK and ZENITH are provisional bank codes. Account masks must match exactly for mapping.
Format recognition is not sender authentication. Do not auto-save parsed results.
Reported balance is retained separately from ledger closing balance, because available balances may differ.
Original evidence is retained in memory only. Persistent evidence, duplicate detection, Android SMS acquisition and transactional ingestion are deferred.
Tests use anonymized versions of the seven supplied layouts. Local Gradle verification is required.
