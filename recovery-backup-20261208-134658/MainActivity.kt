package com.bapa

import android.Manifest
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
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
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
    var theme by remember { mutableStateOf(prefs.getString("theme", "System") ?: "System") }
    val dark = theme == "Dark" || (theme == "System" && isSystemInDarkTheme())
    MaterialTheme(colorScheme = if (dark) darkColorScheme(primary = Color(0xFF75D5C5)) else lightColorScheme(primary = Color(0xFF126F68), secondary = Color(0xFF102B3A))) {
        val scope = rememberCoroutineScope()
        var db by remember { mutableStateOf<com.bapa.core.database.BapaDatabase?>(null) }
        var error by remember { mutableStateOf("") }
        LaunchedEffect(Unit) {
            try { db = withContext(Dispatchers.IO) { DatabaseProvider.getDatabase(context.applicationContext) } }
            catch (e: Exception) { error = "Database initialization failed. Existing data has not been reset." }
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
            var audit by remember { mutableStateOf<AuditSummary?>(null) }
            var expenses by remember { mutableStateOf<ExpenseSummary?>(null) }
            var month by remember { mutableStateOf(LocalDate.now(ZoneId.of("Africa/Lagos")).withDayOfMonth(1)) }
            suspend fun refresh() {
                allAccounts = accounts.getAllAccounts().filter { it.currencyCode == "NGN" }
                if (allAccounts.none { it.accountId == selected }) selected = allAccounts.firstOrNull { it.isActive }?.accountId ?: allAccounts.firstOrNull()?.accountId.orEmpty()
                txs = if (selected.isBlank()) emptyList() else transactions.getTransactionsByAccount(selected)
                evidence = database.smsEvidenceDao().getAll()
                audit = null; expenses = null
            }
            fun run(action: suspend () -> Unit) {
                if (busy) return
                busy = true; notice = ""
                scope.launch { try { action() } catch (e: Exception) { notice = "Operation failed. Check input and account selection." } finally { busy = false } }
            }
            LaunchedEffect(database) { run { refresh() } }
            val account = allAccounts.firstOrNull { it.accountId == selected }
            var inbox by remember { mutableStateOf(emptyList<SmsMessage>()) }
            fun readInbox() = run {
                val registry = SmsParserRegistry()
                inbox = InboxReader(context).readSince(0, 500).filter { registry.parse(it) is SmsParseResult.Parsed }
                notice = "${inbox.size} recognised alerts among up to 500 recent messages. Select an alert to stage."
            }
            val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                if (granted) readInbox() else notice = "SMS access declined. Paste an alert instead."
            }
            Scaffold(bottomBar = { NavigationBar { listOf("Home", "Records", "Audit", "Expenses", "Settings").forEach { tab ->
                NavigationBarItem(selected = page == tab, onClick = { if (!busy) page = tab }, icon = { Text(tab.take(1)) }, label = { Text(tab) })
            } } }) { padding ->
                Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("BAPA", style = MaterialTheme.typography.headlineMedium)
                    Text("Know where your money goes.")
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (notice.isNotBlank()) Text(notice, color = MaterialTheme.colorScheme.primary)
                    if (account != null) Text("Account: ${account.bankCode} ${account.accountNumberMasked}")
                    else Text("Register a masked bank account in Settings to begin.")
                    when (page) {
                        "Home" -> {
                            Text("Recorded cash movements", style = MaterialTheme.typography.titleLarge)
                            Text("Credits: ${money(txs.filter { it.direction == TransactionDirection.CREDIT }.sumOf { it.amountKobo })}")
                            Text("Debits: ${money(txs.filter { it.direction == TransactionDirection.DEBIT }.sumOf { it.amountKobo })}")
                            val latest = txs.sortedByDescending { it.occurredAt }.firstNotNullOfOrNull { t -> evidence.firstOrNull { it.transactionId == t.transactionId && it.reportedBalanceKobo != null } }
                            Text("Last reported balance: ${latest?.reportedBalanceKobo?.let { money(it) } ?: "Unavailable"} (${latest?.balanceKind ?: "unknown"})")
                            Text("SMS records may be incomplete; this is not a live bank balance.")
                            Button(onClick = { page = "Import" }, enabled = !busy) { Text("Import bank alerts") }
                            txs.take(5).forEach { TransactionLine(it) }
                        }
                        "Settings" -> {
                            var bank by remember { mutableStateOf("GTBANK") }
                            var mask by remember { mutableStateOf("") }
                            var name by remember { mutableStateOf("") }
                            Text("Register account", style = MaterialTheme.typography.titleLarge)
                            Row { listOf("GTBANK", "ZENITH").forEach { code -> FilterChip(selected = bank == code, onClick = { bank = code }, label = { Text(code) }) } }
                            OutlinedTextField(mask, { mask = it }, label = { Text("Exact masked account from SMS") })
                            OutlinedTextField(name, { name = it }, label = { Text("Account nickname (optional)") })
                            Button(enabled = !busy, onClick = { run {
                                val m = mask.trim(); require(m.matches(Regex("[0-9*]+")) && m.contains('*') && m.any { it.isDigit() })
                                require(allAccounts.none { it.bankCode == bank && it.accountNumberMasked == m })
                                val now = System.currentTimeMillis()
                                if (banks.getBank(bank) == null) banks.addBank(Bank(bank, if (bank == "GTBANK") "Guaranty Trust Bank" else "Zenith Bank", true, now, now))
                                val id = UUID.randomUUID().toString()
                                accounts.addAccount(BankAccount(id, bank, m, name.ifBlank { null }, "NGN", false, now, now))
                                accounts.activateAccount(id); selected = id; refresh(); mask = ""; name = ""; notice = "Account registered."
                            } }) { Text("Register account") }
                            allAccounts.forEach { a -> OutlinedButton(enabled = !busy, onClick = { run { accounts.activateAccount(a.accountId); selected = a.accountId; refresh() } }) { Text("${a.bankCode} ${a.accountNumberMasked}${if (selected == a.accountId) " (selected)" else ""}") } }
                            Text("Appearance")
                            Row { listOf("System", "Light", "Dark").forEach { mode -> FilterChip(selected = theme == mode, onClick = { theme = mode; prefs.edit().putString("theme", mode).apply() }, label = { Text(mode) }) } }
                        }
                        "Import" -> {
                            var body by remember { mutableStateOf("") }
                            Text("Import selected alerts only. Never paste OTPs or passwords.")
                            OutlinedTextField(body, { body = it }, label = { Text("Paste bank alert") }, modifier = Modifier.fillMaxWidth(), minLines = 4)
                            Button(enabled = !busy && body.isNotBlank(), onClick = { run { importer.stage(SmsMessage(null, body, System.currentTimeMillis())); body = ""; refresh() } }) { Text("Stage for review") }
                            OutlinedButton(enabled = !busy, onClick = { permission.launch(Manifest.permission.READ_SMS) }) { Text("Read recent SMS inbox") }
                            inbox.forEach { m -> Card { Column(Modifier.padding(10.dp)) { Text(m.originalBody); Button(enabled = !busy, onClick = { run { importer.stage(m); inbox = inbox.filterNot { it == m }; refresh() } }) { Text("Stage this alert") } } } }
                            evidence.filter { it.status != "IMPORTED" }.forEach { e ->
                                Card { Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(e.status); Text(e.originalBody); e.reason?.let { Text(it) }
                                    val parsed = (SmsParserRegistry().parse(SmsMessage(e.sender, e.originalBody, e.receivedAt)) as? SmsParseResult.Parsed)?.transaction
                                    if (parsed != null) Text("${parsed.bankCode} ${parsed.accountNumberMasked} • ${parsed.direction} ${money(parsed.amountKobo)}")
                                    val matches = account != null && parsed != null && parsed.bankCode == account.bankCode && parsed.accountNumberMasked == account.accountNumberMasked && parsed.warnings.isEmpty()
                                    if (matches && account != null) Button(enabled = !busy, onClick = { run { val result = importer.confirm(e.evidenceId, account, e.reason == "Possible duplicate transaction"); refresh(); notice = if (result.status == "IMPORTED") "Transaction saved." else "Possible duplicate: review before overriding." } }) { Text(if (e.reason == "Possible duplicate transaction") "Confirm despite possible duplicate" else "Confirm transaction") }
                                    else Text("Select matching account or review unsupported/incomplete alert.")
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
                            Button(enabled = !busy && account != null, onClick = { run { audit = analysis.audit(selected) } }) { Text("Run audit") }
                            audit?.let { a -> Text("${a.transactionCount} transactions • ${a.reconciledPairs} reconciled pairs"); Text("Bank charges: ${money(a.bankChargesKobo)}"); Text("${a.findings.size} findings (not proof of bank error)"); a.findings.forEach { finding -> Card { Column(Modifier.padding(12.dp)) { Text(label(finding.type.name)); Text(finding.explanation); finding.differenceKobo?.let { Text(money(it)) } } } } }
                        }
                        "Expenses" -> {
                            var budgetCategory by remember { mutableStateOf("FOOD") }
                            var budgetAmount by remember { mutableStateOf("") }
                            Row { OutlinedButton(onClick = { month = month.minusMonths(1); expenses = null }) { Text("Previous") }; Text(month.toString().take(7), Modifier.padding(10.dp)); OutlinedButton(onClick = { month = month.plusMonths(1); expenses = null }) { Text("Next") } }
                            fun key(c: ExpenseCategory) = "budget:$selected:$month:${c.name}"
                            Button(enabled = !busy && account != null, onClick = { run { val limits = ExpenseCategory.values().mapNotNull { c -> prefs.getLong(key(c), 0).takeIf { it > 0 }?.let { BudgetLimit(c, it) } }; expenses = analysis.expenses(selected, SpendingPeriods.month(month.year, month.monthValue), limits) } }) { Text("Analyze month") }
                            OutlinedTextField(budgetCategory, { budgetCategory = it }, label = { Text("Budget category code") })
                            OutlinedTextField(budgetAmount, { budgetAmount = it }, label = { Text("Monthly budget (NGN)") })
                            OutlinedButton(enabled = !busy && account != null, onClick = { run { val c = ExpenseCategory.valueOf(budgetCategory.trim().uppercase()); prefs.edit().putLong(key(c), amount(budgetAmount)).apply(); expenses = null; notice = "Budget saved. Analyze month to refresh." } }) { Text("Save budget") }
                            expenses?.let { e -> Text("Inflows: ${money(e.totalInflowsKobo)}"); Text("Outflows: ${money(e.totalOutflowsKobo)}"); Text("Classified consumption: ${money(e.consumptionKobo)}"); e.categoryTotals.entries.sortedByDescending { it.value }.forEach { (c,v) -> Text("${label(c.name)}: ${money(v)}") }; e.budgets.forEach { Text("${it.category}: ${money(it.spentKobo)} / ${money(it.limitKobo)}${if (it.exceeded) " — exceeded" else ""}") }; e.insights.forEach { Text(it) } }
                        }
                    }
                }
            }
        }
    }
}
@Composable private fun TransactionLine(t: BankTransaction) { Text(t.description, style = MaterialTheme.typography.titleSmall); Text("${t.direction} ${money(t.amountKobo)}") }
