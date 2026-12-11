package com.bapa.core.backup

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.bapa.core.database.BapaDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream

@Composable
fun BackupPanel(db: BapaDatabase, busy: Boolean, run: (suspend () -> Unit) -> Unit, refresh: suspend () -> Unit, notice: (String) -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("bapa_backup",0) }
    var password by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    var preview by remember { mutableStateOf<JSONObject?>(null) }
    var last by remember { mutableStateOf(prefs.getLong("last",0)) }
    var interval by remember { mutableStateOf(prefs.getInt("interval",7)) }
    var pending by remember { mutableStateOf(false) }
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        pending = false
        val secret = password.toCharArray(); password = ""; repeat = ""
        if(uri == null) secret.fill(' ')
        else run {
            try {
                withContext(Dispatchers.IO) {
                    val plain = BackupStore.snapshot(db,context)
                    val encrypted = try { BackupCrypto.encrypt(plain,secret) } finally { plain.fill(0) }
                    context.contentResolver.openOutputStream(uri,"wt")!!.use { it.write(encrypted) }
                    // Verify the provider returned the complete ciphertext before recording success.
                    check(readBackup(context,uri).contentEquals(encrypted)) { "Backup verification failed." }
                }
                last = System.currentTimeMillis(); prefs.edit().putLong("last",last).apply()
                notice("Encrypted backup created and verified.")
            } finally { secret.fill(' ') }
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        pending = false
        val secret = password.toCharArray(); password = ""; repeat = ""
        if(uri == null) secret.fill(' ')
        else run {
            try {
                preview = withContext(Dispatchers.IO) {
                    val plain = try { BackupCrypto.decrypt(readBackup(context,uri),secret) } catch (e: javax.crypto.AEADBadTagException) { throw IllegalArgumentException("Incorrect backup password or damaged backup.") }
                    try { BackupStore.validate(plain) } finally { plain.fill(0) }
                }
            } finally { secret.fill(' ') }
        }
    }
    HorizontalDivider()
    Text("Backup & Restore", style = MaterialTheme.typography.titleLarge)
    Text("Keep a separate encrypted copy. Forgotten passwords cannot be recovered. Restore replaces existing financial records; create a fresh backup first.")
    Text(if(last == 0L) "No verified backup yet" else "Last verified backup: ${java.text.DateFormat.getDateTimeInstance().format(java.util.Date(last))}")
    if(interval > 0 && (last == 0L || System.currentTimeMillis()-last >= interval*86400000L)) Text("Backup due: keep a recent copy outside this device.")
    Text("Backup reminder interval")
    listOf(0,1,3,7,14,30).forEach { days ->
        Row { RadioButton(selected=interval==days,enabled=!busy && !pending,onClick={ interval=days; prefs.edit().putInt("interval",days).apply(); BackupReminder.schedule(context) }); Text(if(days==0) "Disabled" else "Every $days day(s)") }
    }
    OutlinedTextField(password,{password=it},label={Text("Backup password (12+ characters)")},visualTransformation=PasswordVisualTransformation(),singleLine=true,enabled=!busy && !pending)
    OutlinedTextField(repeat,{repeat=it},label={Text("Confirm password for new backup")},visualTransformation=PasswordVisualTransformation(),singleLine=true,enabled=!busy && !pending)
    Button(enabled=!busy && !pending && password.length in 12..256 && password==repeat,onClick={pending=true; create.launch("BAPA-${System.currentTimeMillis()}.bapa")}) { Text("Create encrypted backup") }
    OutlinedButton(enabled=!busy && !pending && password.length in 12..256,onClick={pending=true; open.launch(arrayOf("*/*"))}) { Text("Preview restore") }
    preview?.let { root ->
        AlertDialog(onDismissRequest={preview=null},title={Text("Replace financial records?")},text={Column { Text(BackupStore.preview(root)); Text("This replaces all current financial records. SMS automation will be paused. Theme and budgets are restored if present; older backups retain budgets for matching account IDs. Interrupted settings restoration is retried when BAPA opens.") }},confirmButton={TextButton(enabled=!busy,onClick={preview=null; run { try { BackupStore.restore(context,db,root) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { notice("Restore incomplete or rejected. Reopen BAPA to recover any pending settings before continuing."); return@run }; interval=prefs.getInt("interval",7); BackupReminder.schedule(context); refresh(); notice("Financial records restored. Reauthorize SMS automation in Settings.") }}) { Text("Replace records") }},dismissButton={TextButton(onClick={preview=null}) { Text("Cancel") }})
    }
}
private fun readBackup(context: android.content.Context, uri: Uri): ByteArray {
    return context.contentResolver.openInputStream(uri)!!.use { input ->
        val output = ByteArrayOutputStream(); val buffer = ByteArray(8192)
        while(true) { val n = input.read(buffer); if(n < 0) break; require(output.size()+n <= BackupCrypto.MAX_BYTES) { "Backup exceeds 32 MiB limit." }; output.write(buffer,0,n) }
        output.toByteArray()
    }
}
