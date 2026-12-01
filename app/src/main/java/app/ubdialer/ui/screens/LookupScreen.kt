package app.ubdialer.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.ubdialer.core.CallerInfo
import app.ubdialer.core.SpamLevel
import app.ubdialer.data.db.ReportTypes
import app.ubdialer.system.ContactsRepository
import app.ubdialer.ui.CallLauncherDialogs
import app.ubdialer.ui.LookupViewModel
import app.ubdialer.ui.components.Chip
import app.ubdialer.ui.components.InfoChips
import app.ubdialer.ui.components.ListRow
import app.ubdialer.ui.components.UbCard
import app.ubdialer.ui.rememberCallLauncher
import app.ubdialer.ui.theme.UbColors

@Composable
fun LookupScreen(vm: LookupViewModel, initial: String?, defaultSimId: String?) {
    val context = LocalContext.current
    val input by vm.input.collectAsState()
    val region by vm.region.collectAsState()
    val result by vm.result.collectAsState()
    val launcher = rememberCallLauncher(defaultSimId)
    var pickRegion by remember { mutableStateOf(false) }
    var report by remember { mutableStateOf(false) }
    var label by remember { mutableStateOf(false) }

    LaunchedEffect(initial) { if (!initial.isNullOrBlank()) vm.input.value = initial }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Look up any number. This works offline and uses only data on this phone.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(
            value = input, onValueChange = { vm.input.value = it.take(40) },
            label = { Text("Phone number") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone)
        )
        OutlinedButton(onClick = { pickRegion = true }, modifier = Modifier.fillMaxWidth()) {
            Text("Country for numbers without a country code: ${vm.regionName(region)} (+${vm.callingCode(region)})")
        }
        result?.let { info -> ResultCard(info, input, vm, launcher::call, { report = true }, { label = true }, context) }
    }

    if (pickRegion) RegionPicker(vm, { pickRegion = false }) { vm.region.value = it; pickRegion = false }
    if (report) ReportDialog(onDismiss = { report = false }) { type, cat, note, name ->
        vm.report(input, type, cat, note, name); report = false
    }
    if (label) NameDialog(onDismiss = { label = false }) { vm.saveLabel(input, it); label = false }
    CallLauncherDialogs(launcher)
}

@Composable
private fun ResultCard(
    info: CallerInfo, input: String, vm: LookupViewModel,
    call: (String) -> Unit, onReport: () -> Unit, onLabel: () -> Unit, context: Context
) {
    val m = info.meta
    UbCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(info.title, style = MaterialTheme.typography.headlineMedium)
            info.identitySource?.let { Text("Name source: $it · Confidence: ${info.confidence.label}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            if (info.displayName == null) Text("No name is known for this number. UB Dialer never guesses names.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            InfoChips(info)
            Fact("Valid number", if (m.valid) "Yes" else if (m.possible) "Possible, but not a known pattern" else "No")
            Fact("Country", m.countryName ?: "Unknown")
            Fact("Type", m.numberType ?: "Unknown")
            Fact("International", m.international ?: "–")
            Fact("National", m.national ?: "–")
            Fact("E.164", m.e164 ?: "–")
            if (info.spamLevel != SpamLevel.NONE || info.spamSummary != null) {
                Text(
                    info.spamSummary ?: "",
                    color = if (info.spamLevel == SpamLevel.HIGH) UbColors.Danger else if (info.spamLevel == SpamLevel.LOW) UbColors.Warning else MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium
                )
                if (info.spamLevel != SpamLevel.NONE) Text("Confidence: ${info.spamConfidence.label}", style = MaterialTheme.typography.bodySmall)
            } else {
                Text("Not found in the downloaded spam lists. That does not prove the number is safe.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Button(onClick = { call(input) }, modifier = Modifier.weight(1f)) { Text("Call") }
        OutlinedButton(onClick = {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("number", m.e164 ?: input))
        }, modifier = Modifier.weight(1f)) { Text("Copy") }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(onClick = { context.startActivity(ContactsRepository.addIntent(m.e164 ?: input)) }, modifier = Modifier.weight(1f)) { Text("Save contact") }
        OutlinedButton(onClick = onLabel, modifier = Modifier.weight(1f)) { Text("Add my note") }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        if (info.blocked) OutlinedButton(onClick = { vm.unblock(input) }, modifier = Modifier.weight(1f)) { Text("Unblock") }
        else OutlinedButton(onClick = { vm.block(input) }, modifier = Modifier.weight(1f)) { Text("Block") }
        OutlinedButton(onClick = onReport, modifier = Modifier.weight(1f)) { Text("Report / correct") }
    }
    Text("Reports are saved on this phone only. UB Dialer has no server, so nothing is sent anywhere.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Fact(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, Modifier.weight(0.4f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, Modifier.weight(0.6f), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun RegionPicker(vm: LookupViewModel, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    var q by remember { mutableStateOf("") }
    var priority by remember { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(Unit) { priority = vm.priority() }
    val all = remember { vm.regions().filter { it != "001" } }
    val ordered = remember(priority, q) {
        val named = all.map { it to vm.regionName(it) }
        val f = named.filter { q.isBlank() || it.second.contains(q, true) || it.first.equals(q, true) || vm.callingCode(it.first).toString() == q.trim().removePrefix("+") }
        f.sortedWith(compareBy({ priority.indexOf(it.first).let { i -> if (i < 0) Int.MAX_VALUE else i } }, { it.second }))
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose country") },
        text = {
            Column {
                OutlinedTextField(q, { q = it }, singleLine = true, label = { Text("Search") }, modifier = Modifier.fillMaxWidth())
                LazyColumn(Modifier.padding(top = 8.dp).heightIn(max = 360.dp)) {
                    items(ordered, key = { it.first }) { (code, name) ->
                        ListRow(name, "$code · +${vm.callingCode(code)}", leading = {}, onClick = { onPick(code) })
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
fun ReportDialog(onDismiss: () -> Unit, onSubmit: (String, String?, String?, String?) -> Unit) {
    var type by remember { mutableStateOf(ReportTypes.SPAM) }
    var cat by remember { mutableStateOf(LookupViewModel.CATEGORIES.first()) }
    var note by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Report or correct") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(type == ReportTypes.SPAM, { type = ReportTypes.SPAM }, { Text("Spam") })
                    FilterChip(type == ReportTypes.NOT_SPAM, { type = ReportTypes.NOT_SPAM }, { Text("Not spam") })
                    FilterChip(type == ReportTypes.CORRECTION, { type = ReportTypes.CORRECTION }, { Text("Correction") })
                }
                if (type == ReportTypes.SPAM) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    LookupViewModel.CATEGORIES.forEach { c -> FilterChip(cat == c, { cat = c }, { Text(c) }) }
                }
                OutlinedTextField(name, { name = it }, label = { Text("Name for this number (optional)") }, singleLine = true)
                OutlinedTextField(note, { note = it }, label = { Text("Note (optional)") })
                Text("Stays on this phone. A name you add is shown only to you, marked as not verified.", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = { onSubmit(type, if (type == ReportTypes.SPAM) cat else null, note, name) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun NameDialog(onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add my own note") },
        text = {
            Column {
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true)
                Text("Shown only on this phone, marked as not verified.", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = { if (name.isNotBlank()) onSave(name) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
