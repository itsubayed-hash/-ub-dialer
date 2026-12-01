package app.ubdialer.ui.screens

import android.text.format.DateUtils
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import app.ubdialer.core.CallerInfo
import app.ubdialer.core.Format
import app.ubdialer.core.SpamLevel
import app.ubdialer.system.CallKind
import app.ubdialer.system.CallRecord
import app.ubdialer.ui.CallLauncherDialogs
import app.ubdialer.ui.HistoryFilter
import app.ubdialer.ui.HistoryViewModel
import app.ubdialer.ui.IdentityViewModel
import app.ubdialer.ui.Perms
import app.ubdialer.ui.components.EmptyState
import app.ubdialer.ui.components.InfoChips
import app.ubdialer.ui.components.ListRow
import app.ubdialer.ui.components.PermissionCard
import app.ubdialer.ui.components.SearchField
import app.ubdialer.ui.components.UbAvatar
import app.ubdialer.ui.rememberCallLauncher
import app.ubdialer.ui.rememberPerms
import app.ubdialer.ui.theme.UbColors

fun kindIcon(kind: CallKind): Pair<ImageVector, Color> = when (kind) {
    CallKind.INCOMING -> Icons.AutoMirrored.Filled.CallReceived to UbColors.Success
    CallKind.OUTGOING -> Icons.AutoMirrored.Filled.CallMade to UbColors.Cyan
    CallKind.MISSED -> Icons.AutoMirrored.Filled.CallMissed to UbColors.Danger
    CallKind.REJECTED, CallKind.BLOCKED -> Icons.Filled.Block to UbColors.Warning
    else -> Icons.Filled.Call to Color.Gray
}

fun kindLabel(r: CallRecord): String {
    val base = when (r.kind) {
        CallKind.INCOMING -> "Incoming"
        CallKind.OUTGOING -> "Outgoing"
        CallKind.MISSED -> "Missed"
        CallKind.REJECTED -> "Rejected"
        CallKind.BLOCKED -> "Blocked"
        CallKind.VOICEMAIL -> "Voicemail"
        CallKind.OTHER -> "Call"
    }
    val time = DateUtils.getRelativeTimeSpanString(r.date, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString()
    return if (r.durationSec > 0) "$base · ${Format.duration(r.durationSec)} · $time" else "$base · $time"
}

/** One call-log row with its caller-ID chips. Shared by Home and History. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CallRow(
    record: CallRecord,
    ids: IdentityViewModel,
    onCall: () -> Unit,
    onLookup: () -> Unit,
    onDelete: (() -> Unit)? = null,
    onBlock: (() -> Unit)? = null
) {
    val version by ids.version.collectAsState()
    val info by produceState<CallerInfo?>(null, record.number, version) {
        value = if (record.number.isBlank()) null else ids.info(record.number)
    }
    var menu by remember { mutableStateOf(false) }
    val (icon, tint) = kindIcon(record.kind)
    val name = record.cachedName?.takeIf { it.isNotBlank() } ?: info?.displayName
    val title = name ?: record.number.ifBlank { "Unknown caller" }
    Box {
        ListRow(
            title = title,
            subtitle = kindLabel(record),
            titleColor = if (record.kind == CallKind.MISSED) UbColors.Danger else Color.Unspecified,
            leading = { UbAvatar(name ?: record.number, null, 44.dp, info?.spamLevel ?: SpamLevel.NONE) },
            chips = { InfoChips(info) },
            trailing = {
                Row {
                    Icon(icon, null, tint = tint, modifier = Modifier.padding(end = 8.dp))
                    IconButton(onClick = onCall) { Icon(Icons.Filled.Call, "Call", tint = MaterialTheme.colorScheme.primary) }
                }
            },
            onClick = onLookup,
            onLongClick = { menu = true }
        )
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text("Number details") }, onClick = { menu = false; onLookup() })
            if (onBlock != null && info?.blocked != true) DropdownMenuItem(text = { Text("Block number") }, onClick = { menu = false; onBlock() })
            if (onDelete != null) DropdownMenuItem(text = { Text("Delete from history") }, onClick = { menu = false; onDelete() })
        }
    }
}

@Composable
fun HistoryScreen(
    vm: HistoryViewModel,
    ids: IdentityViewModel,
    defaultSimId: String?,
    onLookup: (String) -> Unit,
    onBlock: (String) -> Unit
) {
    val perms = rememberPerms(Perms.CALL_LOG) { vm.refresh() }
    val list by vm.visible.collectAsState()
    val filter by vm.filter.collectAsState()
    val query by vm.query.collectAsState()
    val launcher = rememberCallLauncher(defaultSimId)
    var confirmClear by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { if (perms.granted) vm.markMissedRead() }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { SearchField(query, { vm.query.value = it }, "Search call history") }
            if (perms.granted) IconButton(onClick = { confirmClear = true }) { Icon(Icons.Filled.DeleteSweep, "Clear all") }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HistoryFilter.entries.forEach { f ->
                FilterChip(selected = f == filter, onClick = { vm.filter.value = f }, label = { Text(f.label) })
            }
        }
        when {
            !perms.granted -> PermissionCard(
                "Show your call history",
                "UB Dialer reads the real call log on this phone. It is never copied or uploaded.",
                "Allow call history", perms.request, Modifier.padding(16.dp)
            )
            list.isEmpty() -> EmptyState("No calls here", "Calls you make and receive will appear in this list.")
            else -> LazyColumn(Modifier.fillMaxSize()) {
                items(list, key = { it.id }) { r ->
                    CallRow(
                        record = r, ids = ids,
                        onCall = { launcher.call(r.number) },
                        onLookup = { onLookup(r.number) },
                        onDelete = { vm.delete(r) },
                        onBlock = { onBlock(r.number) }
                    )
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Delete all call history?") },
            text = { Text("This removes every entry from the phone's call log. It cannot be undone.") },
            confirmButton = { TextButton(onClick = { confirmClear = false; vm.clearAll() }) { Text("Delete all", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } }
        )
    }
    CallLauncherDialogs(launcher)
}
