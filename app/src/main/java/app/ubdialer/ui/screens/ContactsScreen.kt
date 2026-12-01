package app.ubdialer.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.ubdialer.system.ContactItem
import app.ubdialer.system.ContactsRepository
import app.ubdialer.ui.CallLauncherDialogs
import app.ubdialer.ui.ContactsViewModel
import app.ubdialer.ui.Perms
import app.ubdialer.ui.components.EmptyState
import app.ubdialer.ui.components.PermissionCard
import app.ubdialer.ui.components.SearchField
import app.ubdialer.ui.components.ListRow
import app.ubdialer.ui.components.UbAvatar
import app.ubdialer.ui.rememberCallLauncher
import app.ubdialer.ui.rememberPerms
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ContactsScreen(vm: ContactsViewModel, onOpen: (Long) -> Unit, defaultSimId: String?) {
    val context = LocalContext.current
    val perms = rememberPerms(Perms.CONTACTS) { vm.refresh() }
    val contacts by vm.visible.collectAsState()
    val query by vm.query.collectAsState()
    val launcher = rememberCallLauncher(defaultSimId)
    val state = rememberLazyListState()
    val scope = rememberCoroutineScope()

    val grouped = remember(contacts) { contacts.sortedBy { it.name.lowercase() }.groupBy { it.initial } }
    val letters = remember(grouped) { grouped.keys.toList() }
    val firstIndex = remember(grouped) {
        var i = 0
        val map = HashMap<Char, Int>()
        grouped.forEach { (k, v) -> map[k] = i; i += v.size + 1 }
        map
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            SearchField(query, { vm.query.value = it }, "Search contacts", Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            when {
                !perms.granted -> PermissionCard(
                    "Show your contacts",
                    "UB Dialer reads the contacts already on your phone. They stay on your phone and are never uploaded.",
                    "Allow contacts", perms.request, Modifier.padding(16.dp)
                )
                contacts.isEmpty() -> EmptyState(
                    if (query.isEmpty()) "No contacts yet" else "No matches",
                    if (query.isEmpty()) "Tap + to add your first contact." else "Try a different name or number."
                )
                else -> Row(Modifier.fillMaxSize()) {
                    LazyColumn(Modifier.weight(1f).fillMaxHeight(), state = state) {
                        grouped.forEach { (letter, list) ->
                            stickyHeader(key = "h$letter") {
                                Text(
                                    letter.toString(),
                                    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(horizontal = 16.dp, vertical = 4.dp),
                                    color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold
                                )
                            }
                            items(list, key = { it.contactId }) { c ->
                                ListRow(
                                    title = c.name,
                                    subtitle = c.numbers.firstOrNull()?.number,
                                    leading = { UbAvatar(c.name, c.photoUri, 44.dp) },
                                    trailing = {
                                        if (c.starred) Icon(Icons.Filled.Star, "Favourite", tint = MaterialTheme.colorScheme.tertiary)
                                    },
                                    onClick = { onOpen(c.contactId) }
                                )
                            }
                        }
                        item { Box(Modifier.padding(bottom = 88.dp)) }
                    }
                    if (letters.size > 1) Column(
                        Modifier.fillMaxHeight().padding(end = 4.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        letters.forEach { l ->
                            Text(
                                l.toString(), fontSize = 11.sp, color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.clickable { scope.launch { state.scrollToItem(firstIndex[l] ?: 0) } }.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
            }
        }
        FloatingActionButton(
            onClick = { context.startActivity(ContactsRepository.addIntent(null)) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            containerColor = MaterialTheme.colorScheme.primary
        ) { Icon(Icons.Filled.PersonAdd, "Add contact") }
    }
    CallLauncherDialogs(launcher)
}

@Composable
fun ContactDetailScreen(
    vm: ContactsViewModel,
    contactId: Long,
    defaultSimId: String?,
    onBack: () -> Unit,
    onLookup: (String) -> Unit
) {
    val context = LocalContext.current
    val all by vm.all.collectAsState()
    val contact: ContactItem? = all.firstOrNull { it.contactId == contactId }
    val launcher = rememberCallLauncher(defaultSimId)
    var confirmDelete by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    if (contact == null) {
        EmptyState("Contact not found", "It may have been deleted.", action = { TextButton(onClick = onBack) { Text("Back") } })
        return
    }

    Column(Modifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        UbAvatar(contact.name, contact.photoUri, 96.dp)
        Text(contact.name, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 12.dp))
        Row(Modifier.padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IconButton(onClick = { contact.numbers.firstOrNull()?.let { launcher.call(it.number) } }) { Icon(Icons.Filled.Call, "Call", tint = MaterialTheme.colorScheme.primary) }
            IconButton(onClick = { contact.numbers.firstOrNull()?.let { context.startActivity(ContactsRepository.smsIntent(it.number)) } }) { Icon(Icons.Filled.Message, "Message", tint = MaterialTheme.colorScheme.primary) }
            IconButton(onClick = { vm.setStarred(contact, !contact.starred) }) {
                Icon(if (contact.starred) Icons.Filled.Star else Icons.Filled.StarBorder, "Favourite", tint = MaterialTheme.colorScheme.tertiary)
            }
            IconButton(onClick = { context.startActivity(ContactsRepository.editIntent(contact.contactId, contact.lookupKey)) }) { Icon(Icons.Filled.Edit, "Edit", tint = MaterialTheme.colorScheme.primary) }
            IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, "Delete", tint = MaterialTheme.colorScheme.error) }
        }
        contact.numbers.forEach { n ->
            ListRow(
                title = n.number,
                subtitle = "Tap to call · long-press for number details",
                leading = { Icon(Icons.Filled.Call, null, tint = MaterialTheme.colorScheme.primary) },
                trailing = {
                    IconButton(onClick = { context.startActivity(ContactsRepository.smsIntent(n.number)) }) { Icon(Icons.Filled.Message, "Message") }
                },
                onClick = { launcher.call(n.number) },
                onLongClick = { onLookup(n.number) }
            )
        }
        message?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp)) }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${contact.name}?") },
            text = { Text("This removes the contact from your phone. It cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    vm.delete(contact) { ok -> if (ok) onBack() else message = "Could not delete this contact. Check the Contacts permission." }
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } }
        )
    }
    CallLauncherDialogs(launcher)
}
