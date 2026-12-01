package app.ubdialer.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.ubdialer.core.NumberUtils
import app.ubdialer.system.CallKind
import app.ubdialer.system.Roles
import app.ubdialer.ui.CallLauncherDialogs
import app.ubdialer.ui.ContactsViewModel
import app.ubdialer.ui.HistoryViewModel
import app.ubdialer.ui.IdentityViewModel
import app.ubdialer.ui.Perms
import app.ubdialer.ui.SettingsViewModel
import app.ubdialer.ui.components.ListRow
import app.ubdialer.ui.components.PermissionCard
import app.ubdialer.ui.components.SearchField
import app.ubdialer.ui.components.SectionHeader
import app.ubdialer.ui.components.UbAvatar
import app.ubdialer.ui.components.UbCard
import app.ubdialer.ui.rememberCallLauncher
import app.ubdialer.ui.rememberPerms

@Composable
fun HomeScreen(
    contacts: ContactsViewModel,
    history: HistoryViewModel,
    ids: IdentityViewModel,
    settings: SettingsViewModel,
    onOpenContact: (Long) -> Unit,
    onLookup: (String) -> Unit,
    onBlock: (String) -> Unit,
    onSeeHistory: () -> Unit,
    onOpenSources: () -> Unit
) {
    val context = LocalContext.current
    val s by settings.settings.collectAsState()
    val launcher = rememberCallLauncher(s.defaultSimId)
    val contactPerm = rememberPerms(Perms.CONTACTS) { contacts.refresh() }
    val logPerm = rememberPerms(Perms.CALL_LOG) { history.refresh() }
    val records by history.records.collectAsState()
    val favourites by contacts.favourites.collectAsState()
    val allContacts by contacts.all.collectAsState()
    val entries by settings.entryCount.collectAsState()
    var query by remember { mutableStateOf("") }
    var isDefault by remember { mutableStateOf(Roles.isDefaultDialer(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { isDefault = Roles.isDefaultDialer(context) }
    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        isDefault = Roles.isDefaultDialer(context)
    }

    val q = query.trim()
    val digits = NumberUtils.clean(q)
    val matchContacts = remember(q, allContacts) {
        if (q.isEmpty()) emptyList() else allContacts.filter { c ->
            c.name.contains(q, true) || (digits.length >= 2 && c.numbers.any { NumberUtils.clean(it.number).contains(digits) })
        }.take(8)
    }
    val matchCalls = remember(q, records) {
        if (q.isEmpty()) emptyList() else records.filter { r ->
            (r.cachedName?.contains(q, true) == true) || (digits.length >= 2 && NumberUtils.clean(r.number).contains(digits))
        }.take(8)
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)) {
        item { SearchField(query, { query = it }, "Search contacts and calls", Modifier.padding(16.dp)) }

        if (q.isNotEmpty()) {
            if (digits.length >= 3) item {
                ListRow("Call or look up $q", "Works with any number", leading = {}, onClick = { onLookup(q) },
                    trailing = { TextButton(onClick = { launcher.call(q) }) { Text("Call") } })
            }
            items(matchContacts, key = { "c${it.contactId}" }) { c ->
                ListRow(c.name, c.numbers.firstOrNull()?.number, leading = { UbAvatar(c.name, c.photoUri, 40.dp) }, onClick = { onOpenContact(c.contactId) })
            }
            items(matchCalls, key = { "r${it.id}" }) { r ->
                CallRow(r, ids, onCall = { launcher.call(r.number) }, onLookup = { onLookup(r.number) })
            }
            return@LazyColumn
        }

        if (!isDefault) item {
            val intent = Roles.dialerRequest(context)
            PermissionCard(
                "Make UB Dialer your phone app",
                "To answer and place calls inside UB Dialer, Android needs you to choose it as your default phone app. You decide in a system window and can change it any time. Emergency calls always keep working.",
                if (intent != null) "Choose in Android settings" else "Not available on this phone",
                { intent?.let { roleLauncher.launch(it) } },
                Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }
        if (!contactPerm.granted) item {
            PermissionCard("Contacts", "Allow contacts to see names, favourites and quick dial.", "Allow contacts", contactPerm.request, Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        }
        if (!logPerm.granted) item {
            PermissionCard("Call history", "Allow call history to see recent and missed calls with caller ID.", "Allow call history", logPerm.request, Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        }

        item {
            UbCard(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), onClick = onOpenSources) {
                Column {
                    Text("Caller ID database", style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (entries == 0) "No spam lists downloaded yet. Tap to download them. Names are only shown for your contacts and your own notes."
                        else "$entries listed numbers and ranges on this phone. Tap for sources and coverage.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (favourites.isNotEmpty()) {
            item { SectionHeader("Quick dial", Modifier.padding(horizontal = 16.dp)) }
            item {
                LazyRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(favourites, key = { it.contactId }) { c ->
                        Column(
                            Modifier.width(68.dp).clickable { c.numbers.firstOrNull()?.let { launcher.call(it.number) } },
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            UbAvatar(c.name, c.photoUri, 56.dp)
                            Text(c.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }

        val missed = records.filter { it.kind == CallKind.MISSED }.take(4)
        if (missed.isNotEmpty()) {
            item { SectionHeader("Missed calls", Modifier.padding(horizontal = 16.dp)) }
            items(missed, key = { "m${it.id}" }) { r ->
                CallRow(r, ids, { launcher.call(r.number) }, { onLookup(r.number) }, onBlock = { onBlock(r.number) })
            }
        }

        val recent = records.take(8)
        item {
            SectionHeader("Recent calls", Modifier.padding(horizontal = 16.dp)) {
                TextButton(onClick = onSeeHistory) { Text("See all") }
            }
        }
        if (recent.isEmpty()) item {
            Text(
                if (logPerm.granted) "No calls yet." else "Allow call history to see your recent calls.",
                Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        items(recent, key = { "r${it.id}" }) { r ->
            CallRow(r, ids, { launcher.call(r.number) }, { onLookup(r.number) }, onBlock = { onBlock(r.number) })
        }
    }
    CallLauncherDialogs(launcher)
}
