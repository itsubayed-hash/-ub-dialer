package app.ubdialer.ui.screens

import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.ubdialer.BuildConfig
import app.ubdialer.core.AutoBlockMode
import app.ubdialer.core.ThemeMode
import app.ubdialer.data.update.SpamSources
import app.ubdialer.system.Roles
import app.ubdialer.ui.LookupViewModel
import app.ubdialer.ui.Perms
import app.ubdialer.ui.SettingsViewModel
import app.ubdialer.ui.components.ListRow
import app.ubdialer.ui.components.SectionHeader
import app.ubdialer.ui.components.SwitchRow
import app.ubdialer.ui.components.UbCard
import app.ubdialer.ui.components.UbLogo
import app.ubdialer.ui.rememberPerms
import java.text.DateFormat
import java.util.Date

@Composable
private fun Page(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}

@Composable
fun SettingsScreen(vm: SettingsViewModel, onNavigate: (String) -> Unit) {
    val s by vm.settings.collectAsState()
    val sims by vm.sims.collectAsState()
    LaunchedEffect(Unit) { vm.loadSims() }
    var pickCountry by remember { mutableStateOf(false) }

    Page {
        SectionHeader("Appearance")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ThemeMode.entries.forEach { m ->
                FilterChip(s.themeMode == m, { vm.setTheme(m) }, { Text(m.name.lowercase().replaceFirstChar { it.uppercase() }) })
            }
        }

        SectionHeader("Calling")
        Text("Default SIM", style = MaterialTheme.typography.bodyLarge)
        if (sims.size < 2) Text(if (sims.isEmpty()) "SIM details need the Phone permission, or this phone has no SIM." else "Only one SIM found, so it is always used.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        else {
            Row(Modifier.clickable { vm.setDefaultSim(null) }, verticalAlignment = Alignment.CenterVertically) { RadioButton(s.defaultSimId == null, { vm.setDefaultSim(null) }); Text("Ask every time") }
            sims.forEach { sim ->
                Row(Modifier.clickable { vm.setDefaultSim(sim.id) }, verticalAlignment = Alignment.CenterVertically) { RadioButton(s.defaultSimId == sim.id, { vm.setDefaultSim(sim.id) }); Text(sim.label) }
            }
        }

        SectionHeader("Caller ID and spam")
        SwitchRow("Caller ID", "Show what is known about incoming and recent numbers.", s.callerIdEnabled, { vm.setCallerId(it) })
        SwitchRow("Spam warnings", "Show a warning when a number is on a downloaded list or you reported it.", s.spamWarnings, { vm.setSpamWarnings(it) })
        SwitchRow(
            "Reject high-severity list matches automatically",
            "Off by default. Lists are community data and can be wrong. Numbers you blocked yourself are always rejected. Emergency numbers are never rejected.",
            s.autoBlock == AutoBlockMode.HIGH_SEVERITY,
            { vm.setAutoBlock(if (it) AutoBlockMode.HIGH_SEVERITY else AutoBlockMode.OFF) }
        )

        SectionHeader("Country priorities")
        Text("Used to read numbers written without a country code, and listed first in country pickers.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        s.priorityCountries.forEachIndexed { i, code ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${i + 1}. ${vm.regionName(code)} ($code)", Modifier.weight(1f))
                IconButton(onClick = { if (i > 0) vm.setPriority(s.priorityCountries.toMutableList().also { java.util.Collections.swap(it, i, i - 1) }) }, enabled = i > 0) { Icon(Icons.Filled.ArrowUpward, "Move up") }
                IconButton(onClick = { if (i < s.priorityCountries.lastIndex) vm.setPriority(s.priorityCountries.toMutableList().also { java.util.Collections.swap(it, i, i + 1) }) }, enabled = i < s.priorityCountries.lastIndex) { Icon(Icons.Filled.ArrowDownward, "Move down") }
                IconButton(onClick = { vm.setPriority(s.priorityCountries - code) }) { Icon(Icons.Filled.Close, "Remove") }
            }
        }
        OutlinedButton(onClick = { pickCountry = true }) { Text("Add country") }

        SectionHeader("More")
        ListRow("Block list", "Numbers you blocked", leading = {}, onClick = { onNavigate("blocklist") })
        ListRow("My reports", "Reports saved on this phone", leading = {}, onClick = { onNavigate("reports") })
        ListRow("Spam database and updates", "Sources, licences and coverage", leading = {}, onClick = { onNavigate("sources") })
        ListRow("Privacy and permissions", "What stays on your phone", leading = {}, onClick = { onNavigate("privacy") })
        ListRow("About UB Dialer", "Version ${BuildConfig.VERSION_NAME}", leading = {}, onClick = { onNavigate("about") })
    }

    if (pickCountry) {
        var q by remember { mutableStateOf("") }
        val all = remember { vm.regions().filter { it != "001" }.map { it to vm.regionName(it) }.sortedBy { it.second } }
        AlertDialog(
            onDismissRequest = { pickCountry = false },
            title = { Text("Add country") },
            text = {
                Column {
                    OutlinedTextField(q, { q = it }, singleLine = true, label = { Text("Search") })
                    LazyColumn(Modifier.padding(top = 8.dp).heightIn(max = 360.dp)) {
                        items(all.filter { q.isBlank() || it.second.contains(q, true) || it.first.equals(q, true) }, key = { it.first }) { (code, name) ->
                            ListRow(name, code, leading = {}, onClick = {
                                if (code !in s.priorityCountries) vm.setPriority(s.priorityCountries + code)
                                pickCountry = false
                            })
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { pickCountry = false }) { Text("Close") } }
        )
    }
}

@Composable
fun BlockListScreen(vm: SettingsViewModel) {
    val list by vm.blocked.collectAsState()
    var add by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Button(onClick = { add = true }) { Text("Block a number") }
        if (list.isEmpty()) Text("No blocked numbers. Calls from numbers you block are rejected automatically while UB Dialer is your call screening app.", Modifier.padding(top = 16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        LazyColumn {
            items(list, key = { it.number }) { b ->
                ListRow(b.number, b.label ?: b.reason, leading = {}, trailing = { TextButton(onClick = { vm.unblock(b.number) }) { Text("Unblock") } })
            }
        }
    }
    if (add) {
        var n by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { add = false },
            title = { Text("Block a number") },
            text = { OutlinedTextField(n, { n = it }, singleLine = true, label = { Text("Number, with country code if possible") }) },
            confirmButton = { TextButton(onClick = { vm.blockWithDefaultRegion(n); add = false }) { Text("Block") } },
            dismissButton = { TextButton(onClick = { add = false }) { Text("Cancel") } }
        )
    }
}

@Composable
fun ReportsScreen(vm: SettingsViewModel) {
    val list by vm.reports.collectAsState()
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("These reports stay on this phone. UB Dialer has no server to send them to.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (list.isEmpty()) Text("No reports yet.", Modifier.padding(top = 16.dp))
        LazyColumn {
            items(list, key = { it.id }) { r ->
                val what = when (r.type) { "SPAM" -> "Spam" + (r.category?.let { " ($it)" } ?: ""); "NOT_SPAM" -> "Not spam"; else -> "Correction" }
                ListRow(r.number, listOfNotNull(what, r.suggestedName, r.note, DateUtils.getRelativeTimeSpanString(r.createdAt).toString()).joinToString(" · "), leading = {},
                    trailing = { IconButton(onClick = { vm.deleteReport(r.id) }) { Icon(Icons.Filled.Close, "Delete report") } })
            }
        }
    }
}

@Composable
fun SourcesScreen(vm: SettingsViewModel) {
    val sources by vm.sources.collectAsState()
    val s by vm.settings.collectAsState()
    val updating by vm.updating.collectAsState()
    val messages by vm.updateMessages.collectAsState()
    val count by vm.entryCount.collectAsState()
    val df = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
    Page {
        Text("$count numbers and ranges stored on this phone", style = MaterialTheme.typography.titleMedium)
        Button(onClick = { vm.updateNow() }, enabled = !updating) { Text(if (updating) "Updating…" else "Update now") }
        messages.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
        SwitchRow("Update automatically every week", "Downloads over HTTPS. Nothing from your phone is uploaded.", s.autoUpdates, { vm.setAutoUpdates(it) })
        SwitchRow("Wi-Fi only", null, s.wifiOnly, { vm.setWifiOnly(it) })

        SectionHeader("Sources")
        SpamSources.all.forEach { def ->
            val row = sources.firstOrNull { it.id == def.id }
            UbCard {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(def.name, style = MaterialTheme.typography.titleMedium)
                    Text("Coverage: ${def.coverage}", style = MaterialTheme.typography.bodySmall)
                    Text("Licence: ${def.license}", style = MaterialTheme.typography.bodySmall)
                    Text(def.attributionUrl, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    Text(
                        if (row == null) "Not downloaded yet." else "${row.recordCount} entries · imported ${df.format(Date(row.importedAt))}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    row?.lastError?.let { Text("Last problem: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                }
            }
        }
        SectionHeader("Honest coverage note")
        Text(
            "No free, verified spam or business-name dataset exists for Bangladesh or India, so UB Dialer ships none. " +
                "For those countries you still get number validation, country and number type, your own contacts, your own blocks and reports. " +
                "United States and Philippines numbers are covered only as far as the lists above go, and those lists are community data that can be wrong or out of date. " +
                "UB Dialer never invents a caller name.",
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

@Composable
fun PrivacyScreen(vm: SettingsViewModel) {
    val context = LocalContext.current
    var confirm by remember { mutableStateOf(false) }
    var isDefault by remember { mutableStateOf(Roles.isDefaultDialer(context)) }
    var isScreening by remember { mutableStateOf(Roles.isCallScreeningHeld(context)) }
    val contacts = rememberPerms(Perms.CONTACTS)
    val log = rememberPerms(Perms.CALL_LOG)
    val calling = rememberPerms(Perms.CALLING)
    val notif = rememberPerms(Perms.NOTIFICATIONS)
    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        isDefault = Roles.isDefaultDialer(context); isScreening = Roles.isCallScreeningHeld(context)
    }
    Page {
        Text("What stays on your phone", style = MaterialTheme.typography.titleMedium)
        Text("• Contacts and call history are read from Android when needed. They are not copied into UB Dialer and never uploaded.\n• Your blocks, reports and notes are stored only on this phone.\n• UB Dialer has no account, no server and no ads. The only network use is downloading the public spam lists over HTTPS.\n• Lookups work offline.", style = MaterialTheme.typography.bodyMedium)

        SectionHeader("Permissions")
        PermRow("Contacts", "Names, favourites, add and edit", contacts.granted, contacts.request)
        PermRow("Call history", "Recent, missed and rejected calls", log.granted, log.request)
        PermRow("Phone", "Place calls, choose a SIM", calling.granted, calling.request)
        PermRow("Notifications", "Incoming call and spam notifications", notif.granted, notif.request)
        OutlinedButton(onClick = { Perms.openAppSettings(context) }) { Text("Open Android app settings") }

        SectionHeader("Phone app roles")
        RoleRow("Default phone app", isDefault, Roles.dialerRequest(context)) { roleLauncher.launch(it) }
        RoleRow("Call screening app", isScreening, Roles.screeningRequest(context)) { roleLauncher.launch(it) }
        Text("Android asks you to confirm each role. UB Dialer never changes them silently.", style = MaterialTheme.typography.bodySmall)

        SectionHeader("Your data")
        OutlinedButton(onClick = { confirm = true }) { Text("Delete my blocks, reports and notes") }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Delete your data?") },
        text = { Text("This removes the block list, reports and notes saved in UB Dialer. Contacts and call history are not touched.") },
        confirmButton = { TextButton(onClick = { confirm = false; vm.clearMyData() }) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } }
    )
}

@Composable
private fun PermRow(title: String, why: String, granted: Boolean, request: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(title); Text(why, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        if (granted) Text("Allowed", color = MaterialTheme.colorScheme.primary) else TextButton(onClick = request) { Text("Allow") }
    }
}

@Composable
private fun RoleRow(title: String, held: Boolean, intent: android.content.Intent?, launch: (android.content.Intent) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f))
        when {
            held -> Text("Active", color = MaterialTheme.colorScheme.primary)
            intent != null -> TextButton(onClick = { launch(intent) }) { Text("Choose") }
            else -> Text("Unavailable", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun AboutScreen() {
    Page {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            UbLogo(48.dp)
            Column { Text("UB Dialer", style = MaterialTheme.typography.headlineMedium); Text("Version ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodySmall) }
        }
        Text("A free, private phone app with honest caller ID. Licensed under Apache-2.0. Source: github.com/itsubayed-hash/-ub-dialer", style = MaterialTheme.typography.bodyMedium)
        SectionHeader("Data and library credits")
        Text("• libphonenumber (Google, Apache-2.0) for number parsing and validation.\n• teleph0ne-spam-list (ODbL 1.0) and PH Scam DB (MIT) for downloadable spam lists. See Spam database for details.\n• Spam lists are community data and may be wrong. UB Dialer never claims a number is confirmed spam.", style = MaterialTheme.typography.bodyMedium)
    }
}
