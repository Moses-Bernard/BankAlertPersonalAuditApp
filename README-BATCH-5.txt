Batch 5: integration foundation
Extract at project root, then run Install-Batch-5.ps1 and bapa.ps1 -Mode Test -CleanTest.
Installer patches database version, migration registration and regression baseline.
New baseline: 152 tests in 14 classes.
Construct services using the SAME BapaDatabase instance and TransactionRepositoryImpl(database.transactionDao()).
Stage only user-selected bank alerts; do not stage the whole inbox or unrelated messages.
InboxReader requires READ_SMS permission; manifest and runtime permission UI deliberately deferred.
Manual input uses SmsMessage and stage; confirm requires a matching account and explicit user action.
Exact evidence fingerprint uses sender, received timestamp and original body. Manual re-entry with different timestamp may not match; amount/time duplicate review is separate.
Do not use allowPossibleDuplicate without explicit review.
Evidence has no foreign key to transactions so it survives transaction deletion; orphan evidence review is deferred.
Unknown bank balance types remain unknown. Audit uses persisted available balances where known.
Database migration and atomic import require device-level testing. Five new JVM tests cover fingerprint behavior only.
No automatic background receiver, UI, permission request, or full end-to-end integration tests included.
