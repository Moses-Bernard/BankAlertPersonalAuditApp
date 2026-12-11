package com.bapa

import android.Manifest
import com.bapa.core.automation.AutomationSettings
import com.bapa.data.sms.worker.SmsSyncScheduler
import androidx.room.InvalidationTracker
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import android.content.pm.PackageManager
import android.content.pm.ApplicationInfo
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextOverflow
import androidx.room.withTransaction
import com.bapa.domain.usecase.AddBankAccountUseCase
import kotlinx.coroutines.CancellationException
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.isSystemInDarkTheme
import com.bapa.core.database.DatabaseProvider
import com.bapa.data.repository.*
import com.bapa.data.local.entity.SmsEvidenceEntity
import com.bapa.data.sms.integration.*
import com.bapa.data.sms.model.*
import com.bapa.data.sms.registry.SmsParserRegistry
import com.bapa.domain.model.*
import com.bapa.domain.audit.*
import com.bapa.domain.expenses.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import java.math.BigDecimal

class MainActivity : ComponentActivity() {
    override fun onResume() {
        super.onResume()
        com.bapa.core.backup.BackupReminder.schedule(this)
        com.bapa.core.notification.NotificationDrain.schedule(this)
        SmsSyncScheduler.schedule(this)
        if (AutomationSettings(this).enabled("sync")) SmsSyncScheduler.enqueue(this)
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE == 0) {
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        } else window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        setContent { BapaApp() }
    }
}
private fun money(kobo: Long) = "₦" + BigDecimal.valueOf(kobo, 2).toPlainString()
private fun amount(text: String): Long = BigDecimal(text.trim()).movePointRight(2).longValueExact().also { require(it > 0) }
private fun label(s: String) = s.replace('_', ' ')

@Composable
private fun BapaApp() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("bapa_ui", 0) }
    val automation = remember { AutomationSettings(context) }
    var automationRevision by remember { mutableStateOf(0) }
    DisposableEffect(automation) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> automationRevision++ }
        automation.prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { automation.prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    var theme by remember { mutableStateOf(prefs.getString("theme", "System") ?: "System") }
    DisposableEffect(prefs) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key -> if (key == "theme") theme = prefs.getString("theme","System") ?: "System" }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val dark = theme == "Dark" || (theme == "System" && isSystemInDarkTheme())
    MaterialTheme(colorScheme = if (dark) darkColorScheme(primary = Color(0xFF75D5C5)) else lightColorScheme(primary = Color(0xFF126F68), secondary = Color(0xFF102B3A), background = Color(0xFFF5F8FA), surface = Color.White, surfaceVariant = Color(0xFFE4EFEE))) {
        val scope = rememberCoroutineScope()
        var db by remember { mutableStateOf<com.bapa.core.database.BapaDatabase?>(null) }
        var error by remember { mutableStateOf("") }
        LaunchedEffect(Unit) {
            try { db = withContext(Dispatchers.IO) { DatabaseProvider.getDatabase(context.applicationContext).also { it.openHelper.writableDatabase; com.bapa.core.backup.BackupStore.recover(context,it); com.bapa.core.backup.BackupReminder.schedule(context) } } }
            catch (e: Exception) { error = "Database initialization failed (${e.javaClass.simpleName}). Existing data has not been reset." }
        }
        val database = db
        if (database == null) { Text(if (error.isBlank()) "Opening BAPA…" else error, Modifier.padding(24.dp)) }
        else {
            val banks = remember(database) { BankRepositoryImpl(database.bankDao()) }
            val accounts = remember(database) { BankAccountRepositoryImpl(database.bankAccountDao()) }
            val transactions = remember(database) { TransactionRepositoryImpl(database.transactionDao()) }
            val importer = remember(database) { SmsImportService(database, transactions) }
            val analysis = remember(database) { StoredAnalysisService(database, transactions) }
            var allAccounts by remember { mutableStateOf(emptyList<BankAccount>()) }
            var selected by remember { mutableStateOf("") }
            var txs by remember { mutableStateOf(emptyList<BankTransaction>()) }
            var evidence by remember { mutableStateOf(emptyList<SmsEvidenceEntity>()) }
            var busy by remember { mutableStateOf(false) }
            var notice by remember { mutableStateOf("") }
            var page by remember { mutableStateOf("Home") }
            var timeline by remember { mutableStateOf(emptyList<BalanceCheckpoint>()) }
            var history by remember { mutableStateOf(emptyList<com.bapa.data.local.entity.AuditHistoryEntity>()) }
            var audit by remember { mutableStateOf<AuditSummary?>(null) }
            var expenses by remember { mutableStateOf<ExpenseSummary?>(null) }
            var month by remember { mutableStateOf(LocalDate.now(ZoneId.of("Africa/Lagos")).withDayOfMonth(1)) }
            suspend fun refresh() {
                allAccounts = accounts.getAllAccounts().filter { it.currencyCode == "NGN" }
                if (allAccounts.none { it.accountId == selected }) selected = allAccounts.firstOrNull { it.isActive }?.accountId ?: allAccounts.firstOrNull()?.accountId.orEmpty()
                txs = if (selected.isBlank()) emptyList() else transactions.getTransactionsByAccount(selected).sortedByDescending { it.occurredAt }
                evidence = database.smsEvidenceDao().getAll()
                audit = null; expenses = null; timeline = emptyList(); history = emptyList()
                if (selected.isNotBlank()) {
                    if (automation.enabled("audit")) { database.withTransaction { val result = analysis.audit(selected); AuditHistoryService(database).record(result); audit = result; timeline = analysis.timeline(selected) } }
                    history = database.auditHistoryDao().list(selected)
                    com.bapa.core.notification.NotificationDrain.schedule(context)
                    val limits = ExpenseCategory.values().mapNotNull { c -> prefs.getLong("budget:$selected:$month:${c.name}", 0).takeIf { it > 0 }?.let { BudgetLimit(c, it) } }
                    expenses = analysis.expenses(selected, SpendingPeriods.month(month.year, month.monthValue), limits)
                }
            }
            fun run(action: suspend () -> Unit) {
                if (busy) return
                busy = true; notice = ""
                scope.launch { try { action() } catch (e: CancellationException) { throw e } catch (e: Exception) { notice = "Operation failed: ${e.javaClass.simpleName}. ${if (e is IllegalArgumentException) e.message.orEmpty() else "Check Diagnostics; no data reset performed."}"; android.util.Log.e("BapaRecovery", "Operation failed: ${e.javaClass.simpleName}") } finally { busy = false } }
            }
            LaunchedEffect(database) { run { refresh() } }
            // Room invalidation observes commits from both manual and background imports.
            LaunchedEffect(database) {
                val changes = Channel<Unit>(Channel.CONFLATED)
                val observer = object : InvalidationTracker.Observer("transactions", "sms_evidence", "bank_accounts") {
                    override fun onInvalidated(tables: Set<String>) { changes.trySend(Unit) }
                }
                withContext(Dispatchers.IO) { database.invalidationTracker.addObserver(observer) }
                try { for (event in changes) { while (busy) delay(100); run { refresh() } } }
                finally { withContext(kotlinx.coroutines.NonCancellable + Dispatchers.IO) { database.invalidationTracker.removeObserver(observer) }; changes.close() }
            }
            val account = allAccounts.firstOrNull { it.accountId == selected }
            var historyDays by remember { mutableStateOf(30) }
            val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> notice = if (granted) { com.bapa.core.notification.NotificationDrain.schedule(context); "Notifications enabled." } else "Notifications declined." }
            var inbox by remember { mutableStateOf(emptyList<SmsMessage>()) }
            fun readInbox() = run {
                val registry = SmsParserRegistry()
                val scanned = InboxReader(context).readSince(0, 500)
                val candidates = withContext(Dispatchers.Default) { scanned.filter { registry.parse(it) !is SmsParseResult.Unsupported } }
                inbox = candidates
                notice = "Scanned ${scanned.size} messages; ${candidates.size} supported or incomplete alerts. Other messages were not retained."
            }
            val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                if (granted) readInbox() else notice = "SMS access declined. Paste an alert instead."
            }
            val autoPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { _ ->
                if (context.checkSelfPermission(Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED) {
                    automation.activate(if (historyDays == 0) 0L else (System.currentTimeMillis() - historyDays.toLong() * 86400000L).coerceAtLeast(0))
                    SmsSyncScheduler.schedule(context); SmsSyncScheduler.enqueue(context, "manual")
                } else notice = "SMS access declined. Automation remains paused."
            }
            Scaffold(bottomBar = { NavigationBar { listOf("Home", "Records", "Audit", "Expenses", "Settings").forEach { tab ->
                NavigationBarItem(selected = page == tab, onClick = { if (!busy) page = tab }, icon = { Icon(when(tab) { "Home" -> Icons.Filled.Home; "Records" -> Icons.AutoMirrored.Filled.List; "Audit" -> Icons.Filled.Security; "Expenses" -> Icons.Filled.BarChart; else -> Icons.Filled.Settings }, contentDescription = tab) }, label = { Text(tab, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall) })
            } } }) { padding ->
                Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Surface(color = Color(0xFF102F40), shape = MaterialTheme.shapes.medium) { Icon(Icons.Filled.AccountBalanceWallet, null, Modifier.padding(14.dp).size(30.dp), tint = Color.White) }
                        Column { Text("BAPA", style = MaterialTheme.typography.headlineMedium); Text("Know where your money goes.", color = MaterialTheme.colorScheme.primary) }
                    }
                    HorizontalDivider()
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (notice.isNotBlank()) Text(notice, color = MaterialTheme.colorScheme.primary)
                    if (account != null) Text("Account: ${account.bankCode} ${account.accountNumberMasked}")
                    else if (page != "Settings") OutlinedButton(onClick = { page = "Settings" }) { Text("Add bank account") }
                    when (page) {
                        "Home" -> {
                            Text("Dashboard", style = MaterialTheme.typography.headlineMedium)
                            Text("Your personal financial overview")
                            val latest = txs.sortedByDescending { it.occurredAt }.firstNotNullOfOrNull { t -> evidence.firstOrNull { it.transactionId == t.transactionId && it.reportedBalanceKobo != null } }
                            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102F40), contentColor = Color.White)) {
                                Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("ACTIVE BANK ACCOUNT", color = Color(0xFF83D2CB))
                                    Text(account?.let { "${it.bankCode} ${it.accountNumberMasked}" } ?: "No bank account added", style = MaterialTheme.typography.titleLarge)
                                    Text(latest?.reportedBalanceKobo?.let { money(it) } ?: "Balance unavailable", style = MaterialTheme.typography.headlineSmall)
                                    Text("Last reported balance (${latest?.balanceKind ?: "unknown"}); not live.")
                                    Button(onClick = { page = "Settings" }) { Text("Manage accounts") }
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { page = "Import" }, modifier = Modifier.weight(1f)) { Text("Import alerts") }
                                OutlinedButton(onClick = { page = "Audit" }, modifier = Modifier.weight(1f)) { Text("Audit") }
                            }
                            Text("Financial overview", style = MaterialTheme.typography.titleLarge)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SummaryTile("Inflows", money(txs.filter { it.direction == TransactionDirection.CREDIT }.sumOf { it.amountKobo }), Modifier.weight(1f))
                                SummaryTile("Outflows", money(txs.filter { it.direction == TransactionDirection.DEBIT }.sumOf { it.amountKobo }), Modifier.weight(1f))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SummaryTile("Transactions", txs.size.toString(), Modifier.weight(1f))
                                SummaryTile("Audit findings", audit?.findings?.size?.toString() ?: "Not run", Modifier.weight(1f))
                            }
                            Text("Recent transactions", style = MaterialTheme.typography.titleLarge)
                            if (txs.isEmpty()) SummaryTile("No transactions yet", "Import a bank alert to begin.", Modifier.fillMaxWidth())
                            txs.take(5).forEach { t -> Card { Column(Modifier.fillMaxWidth().padding(12.dp)) { TransactionLine(t) } } }
                            Text("Audit status", style = MaterialTheme.typography.titleLarge)
                            SummaryTile("Audit", audit?.let { "${it.findings.size} findings" } ?: "No audit performed", Modifier.fillMaxWidth())
                            Text("Your finances. Your records. Your control.", color = MaterialTheme.colorScheme.primary)
                        }
                        "Settings" -> {
                            com.bapa.core.backup.BackupPanel(database, busy, { action -> run(action) }, { refresh() }, { notice = it })
                            var bank by remember { mutableStateOf("GTBANK") }
                            var mask by remember { mutableStateOf("") }
                            var name by remember { mutableStateOf("") }
                            Text("Register account", style = MaterialTheme.typography.titleLarge)
                            Row { listOf("GTBANK", "ZENITH").forEach { code -> FilterChip(selected = bank == code, onClick = { bank = code }, label = { Text(code) }) } }
                            OutlinedTextField(mask, { mask = it }, label = { Text("Exact masked account from SMS") })
                            OutlinedTextField(name, { name = it }, label = { Text("Account nickname (optional)") })
                            Button(enabled = !busy, onClick = { run {
                                val m = mask.trim().replace(" ", ""); require(m.matches(Regex("[0-9*]+")) && m.contains('*') && m.any { it.isDigit() }) { "Enter the exact masked account from your alert, e.g. ******1234." }
                                require(allAccounts.none { it.bankCode == bank && it.accountNumberMasked == m }) { "Account already registered; select it below." }
                                val now = System.currentTimeMillis()
                                database.withTransaction {
                                if (banks.getBank(bank) == null) banks.addBank(Bank(bank, if (bank == "GTBANK") "Guaranty Trust Bank" else "Zenith Bank", true, now, now))
                                val id = UUID.randomUUID().toString()
                                val result = AddBankAccountUseCase(accounts, banks)(BankAccount(id, bank, m, name.ifBlank { null }, "NGN", false, now, now))
                                require(result == AddBankAccountUseCase.Result.Saved) { "Account validation failed; check bank and mask." }
                                accounts.activateAccount(id); selected = id
                                }; refresh(); mask = ""; name = ""; notice = "Account registered."
                            } }) { Text("Register account") }
                            allAccounts.forEach { a -> var editBank by remember(a.accountId, a.bankCode) { mutableStateOf(a.bankCode) }; var editMask by remember(a.accountId, a.accountNumberMasked) { mutableStateOf(a.accountNumberMasked) }; Row { listOf("GTBANK", "ZENITH").forEach { code -> FilterChip(selected = editBank == code, onClick = { editBank = code }, label = { Text(code) }) } }; OutlinedTextField(editMask, { editMask = it }, label = { Text("Masked account") }); var nickname by remember(a.accountId, a.accountName) { mutableStateOf(a.accountName.orEmpty()) }; OutlinedTextField(nickname, { nickname = it }, label = { Text("Account nickname") }); OutlinedButton(enabled = !busy, onClick = { run { database.withTransaction {
                                val original = requireNotNull(accounts.getAccount(a.accountId))
                                val proposed = original.copy(bankCode = editBank, accountNumberMasked = editMask.trim(), accountName = nickname.trim().ifBlank { null }, updatedAt = System.currentTimeMillis())
                                val hasRecords = transactions.getTransactionCount(a.accountId) > 0 || database.auditHistoryDao().list(a.accountId).isNotEmpty() || database.smsEvidenceDao().getAll().any { it.status == "IMPORTED" && it.transactionId != null && transactions.getTransaction(it.transactionId)?.accountId == a.accountId }
                                AccountEditPolicy.validate(original, proposed, hasRecords, accounts.getAllAccounts())
                                if (banks.getBank(editBank) == null) banks.addBank(Bank(editBank, if (editBank == "GTBANK") "Guaranty Trust Bank" else "Zenith Bank", true, System.currentTimeMillis(), System.currentTimeMillis()))
                                require(banks.getBank(editBank)?.isEnabled == true)
                                accounts.updateAccount(proposed)
                            }; refresh() } }) { Text("Save account") }; OutlinedButton(enabled = !busy, onClick = { run { accounts.activateAccount(a.accountId); selected = a.accountId; refresh() } }) { Text("${a.bankCode} ${a.accountNumberMasked}${if (selected == a.accountId) " (selected)" else ""}") } }
                            Text("SMS automation", style = MaterialTheme.typography.titleLarge)
                            Text(if (automationRevision >= 0 && automation.consent) "Automation authorised" else "Automation paused — choose historical period and enable.")
                            if (!automation.consent) { Column { listOf(30, 90, 180, 365, 0).forEach { days -> FilterChip(selected = historyDays == days, onClick = { historyDays = days }, label = { Text(if (days == 0) "All available messages" else "${days} days") }) } } }
                            if (!automation.consent) Button(onClick = { autoPermission.launch(arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS)) }) { Text(if (historyDays == 0) "Enable automation (all history)" else "Enable automation ($historyDays days)") }
                            else OutlinedButton(onClick = { automation.pause(); SmsSyncScheduler.pause(context) }) { Text("Pause automation") }
                            AutomationSettings.options.forEach { (key, title) ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(title, Modifier.weight(1f)); Switch(checked = automationRevision >= 0 && automation.enabled(key), onCheckedChange = { automation.set(key, it); SmsSyncScheduler.schedule(context) })
                                }
                            }
                            Text("Synchronisation target: every 6 hours. Notifications hide financial details.")
                            if (android.os.Build.VERSION.SDK_INT >= 33) OutlinedButton(onClick = { notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS) }) { Text("Allow notifications") }
                            Text("Last sync: " + automation.prefs.getString("status", "Not run") + " • scanned " + automation.prefs.getInt("lastScanned", 0) + " • imported " + automation.prefs.getInt("lastImported", 0))
                            OutlinedButton(enabled = automation.consent, onClick = { SmsSyncScheduler.enqueue(context, "manual") }) { Text("Synchronise now") }
                            Text("Diagnostics", style = MaterialTheme.typography.titleLarge)
                            Text("Database opened • ${allAccounts.size} accounts • ${txs.size} selected account transactions • ${evidence.size} evidence records")
                            Text("SMS permission: ${if (context.checkSelfPermission(Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED) "Granted" else "Not granted"}")
                            OutlinedButton(onClick = { run { refresh(); notice = "Database read succeeded." } }, enabled = !busy) { Text("Check database") }
                            Text("Appearance")
                            Row { listOf("System", "Light", "Dark").forEach { mode -> FilterChip(selected = theme == mode, onClick = { theme = mode; prefs.edit().putString("theme", mode).apply() }, label = { Text(mode) }) } }
                        }
                        "Import" -> {
                            var body by remember { mutableStateOf("") }
                            Text("Import selected alerts only. Never paste OTPs or passwords.")
                            OutlinedTextField(body, { body = it }, label = { Text("Paste bank alert") }, modifier = Modifier.fillMaxWidth(), minLines = 4)
                            Button(enabled = !busy && body.isNotBlank(), onClick = { run { importer.stage(SmsMessage(null, body, System.currentTimeMillis())); body = ""; refresh(); notice = "Alert staged. Review below." } }) { Text("Stage for review") }
                            OutlinedButton(enabled = !busy, onClick = { if (context.checkSelfPermission(Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED) readInbox() else permission.launch(Manifest.permission.READ_SMS) }) { Text("Read recent SMS inbox") }
                            inbox.forEach { m -> Card { Column(Modifier.padding(10.dp)) { Text(m.originalBody); Button(enabled = !busy, onClick = { run { importer.stage(m); inbox = inbox.filterNot { it == m }; refresh() } }) { Text("Stage this alert") } } } }
                            evidence.filter { it.status != "IMPORTED" }.forEach { e ->
                                Card { Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(e.status); Text(e.originalBody); e.reason?.let { Text(it) }
                                    val parsed = (SmsParserRegistry().parse(SmsMessage(e.sender, e.originalBody, e.receivedAt)) as? SmsParseResult.Parsed)?.transaction
                                    if (parsed != null) Text("${parsed.bankCode} ${parsed.accountNumberMasked} • ${parsed.direction} ${money(parsed.amountKobo)}")
                                    val matched = allAccounts.filter { a -> parsed != null && parsed.bankCode == a.bankCode && parsed.accountNumberMasked == a.accountNumberMasked }
                                    val target = matched.singleOrNull()
                                    val matches = target != null && parsed != null && parsed.warnings.isEmpty()
                                    if (matches && target != null) Button(enabled = !busy, onClick = { run { val result = importer.confirm(e.evidenceId, target, e.reason == "Possible duplicate transaction"); refresh(); notice = if (result.status == "IMPORTED") "Transaction saved." else "Possible duplicate: review before overriding." } }) { Text(if (e.reason == "Possible duplicate transaction") "Confirm despite possible duplicate" else "Confirm transaction") }
                                    else { Text("Register the exact account mask or review incomplete alert."); if (parsed != null && matched.isEmpty()) OutlinedButton(onClick = { page = "Settings" }) { Text("Register matching account") } }
                                } }
                            }
                        }
                        "Records" -> {
                            var search by remember { mutableStateOf("") }
                            OutlinedTextField(search, { search = it }, label = { Text("Search transactions") })
                            Button(onClick = { page = "Import" }, enabled = !busy) { Text("Import alerts") }
                            txs.filter { it.description.contains(search, true) }.forEach { t -> Card { Column(Modifier.padding(12.dp)) { TransactionLine(t); evidence.firstOrNull { it.transactionId == t.transactionId }?.let { Text("Original alert: ${it.originalBody}") }; if (t.direction == TransactionDirection.DEBIT) { var category by remember(t.transactionId) { mutableStateOf(t.category.orEmpty()) }; OutlinedTextField(category, { category = it }, label = { Text("Category code") }); Text(ExpenseCategory.values().joinToString { it.name }); OutlinedButton(enabled = !busy, onClick = { run { require(category.isBlank() || ExpenseCategory.values().any { it.name == category }); transactions.updateTransaction(t.copy(category = category.ifBlank { null })); refresh() } }) { Text("Save category") } } } } }
                        }
                        "Audit" -> {
                            Button(enabled = !busy && account != null, onClick = { run { database.withTransaction { val result = analysis.audit(selected); AuditHistoryService(database).record(result); audit = result; timeline = analysis.timeline(selected) }; history = database.auditHistoryDao().list(selected) } }) { Text("Run audit") }; if (txs.isEmpty()) Text("Import transactions for the selected account first.")
                            history.forEach { h -> Card { Column(Modifier.padding(12.dp)) { Text("${label(h.type)} — ${label(h.status)}"); Text(h.explanation); h.differenceKobo?.let { Text(money(it)) }; if (h.status == "OPEN") OutlinedButton(enabled = !busy, onClick = { run { AuditHistoryService(database).acknowledge(selected, h.findingId); history = database.auditHistoryDao().list(selected) } }) { Text("Acknowledge") } } } }
                            timeline.firstOrNull()?.inferredOpeningKobo?.let { Text("Inferred opening balance: ${money(it)} (not independently verified)") }
                            timeline.filter { it.expectedKobo != null }.forEach { point -> Card { Column(Modifier.padding(12.dp)) { Text(java.time.Instant.ofEpochMilli(point.occurredAt).atZone(ZoneId.of("Africa/Lagos")).toLocalDateTime().toString()); Text("Expected: ${money(requireNotNull(point.expectedKobo))}"); Text("Reported: ${point.reportedKobo?.let { money(it) } ?: "Unavailable"}"); point.differenceKobo?.let { Text("Difference: ${money(it)}") }; point.previousAt?.let { Text("From: ${java.time.Instant.ofEpochMilli(it).atZone(ZoneId.of("Africa/Lagos")).toLocalDateTime()}") } } } }
                            audit?.let { a -> Text("${a.transactionCount} transactions • ${a.reconciledPairs} reconciled pairs"); Text("Bank charges: ${money(a.bankChargesKobo)}"); Text("${a.findings.size} findings (not proof of bank error)"); a.findings.forEach { finding -> Card { Column(Modifier.padding(12.dp)) { Text(label(finding.type.name)); Text(finding.explanation); finding.differenceKobo?.let { Text(money(it)) } } } } }
                        }
                        "Expenses" -> {
                            var budgetCategory by remember { mutableStateOf("FOOD") }
                            LaunchedEffect(selected, month) { while (busy) delay(100); run { refresh() } }
                            var budgetAmount by remember { mutableStateOf("") }
                            Row { OutlinedButton(onClick = { month = month.minusMonths(1); expenses = null }) { Text("Previous") }; Text(month.toString().take(7), Modifier.padding(10.dp)); OutlinedButton(onClick = { month = month.plusMonths(1); expenses = null }) { Text("Next") } }
                            fun key(c: ExpenseCategory) = "budget:$selected:$month:${c.name}"
                            Button(enabled = !busy && account != null, onClick = { run { val limits = ExpenseCategory.values().mapNotNull { c -> prefs.getLong(key(c), 0).takeIf { it > 0 }?.let { BudgetLimit(c, it) } }; expenses = analysis.expenses(selected, SpendingPeriods.month(month.year, month.monthValue), limits) } }) { Text("Analyze month") }
                            var categoryMenu by remember { mutableStateOf(false) }
                            Box { OutlinedButton(onClick = { categoryMenu = true }) { Text(label(budgetCategory)) }; DropdownMenu(expanded = categoryMenu, onDismissRequest = { categoryMenu = false }) { ExpenseCategory.values().forEach { c -> DropdownMenuItem(text = { Text(label(c.name)) }, onClick = { budgetCategory = c.name; categoryMenu = false }) } } }
                            OutlinedTextField(budgetAmount, { budgetAmount = it }, label = { Text("Monthly budget (NGN)") })
                            OutlinedButton(enabled = !busy && account != null, onClick = { run { val c = ExpenseCategory.valueOf(budgetCategory.trim().uppercase()); prefs.edit().putLong(key(c), amount(budgetAmount)).apply(); refresh(); notice = "Budget saved." } }) { Text("Save budget") }
                            expenses?.let { e -> Text("Inflows: ${money(e.totalInflowsKobo)}"); Text("Outflows: ${money(e.totalOutflowsKobo)}"); Text("Classified consumption: ${money(e.consumptionKobo)}"); Text("Net cash flow: ${money(e.totalInflowsKobo - e.totalOutflowsKobo)}"); Text("Transfers and withdrawals are not necessarily consumption."); e.categoryTotals.entries.sortedByDescending { it.value }.forEach { (c,v) -> Text("${label(c.name)}: ${money(v)}"); if (e.totalOutflowsKobo > 0) LinearProgressIndicator(progress = { (v.toDouble() / e.totalOutflowsKobo).coerceIn(0.0, 1.0).toFloat() }, modifier = Modifier.fillMaxWidth()) }; e.budgets.forEach { Text("${it.category}: ${money(it.spentKobo)} / ${money(it.limitKobo)}${if (it.exceeded) " — exceeded" else ""}") }; e.recurringCandidates.forEach { Text("Possible recurring: ${it.description} • ${money(it.amountKobo)} • ${it.occurrences} occurrences") }; e.insights.forEach { Text(it) } }
                        }
                    }
                }
            }
        }
    }
}
@Composable private fun TransactionLine(t: BankTransaction) { Text(t.description, style = MaterialTheme.typography.titleSmall); Text("${t.direction} ${money(t.amountKobo)}") }

@Composable private fun SummaryTile(label: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier = modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(label, style = MaterialTheme.typography.labelLarge)
            Text(value, style = MaterialTheme.typography.titleMedium)
        }
    }
}
