package app.ubdialer.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.ubdialer.core.NumberUtils
import app.ubdialer.system.ContactsRepository
import app.ubdialer.ui.CallLauncherDialogs
import app.ubdialer.ui.DialerViewModel
import app.ubdialer.ui.components.InfoChips
import app.ubdialer.ui.components.ListRow
import app.ubdialer.ui.components.UbAvatar
import app.ubdialer.ui.rememberCallLauncher
import app.ubdialer.ui.theme.DialNumberStyle
import app.ubdialer.ui.theme.UbColors

private val KEYS = listOf(
    "1" to "", "2" to "ABC", "3" to "DEF",
    "4" to "GHI", "5" to "JKL", "6" to "MNO",
    "7" to "PQRS", "8" to "TUV", "9" to "WXYZ",
    "*" to "", "0" to "+", "#" to ""
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DialerScreen(vm: DialerViewModel, defaultSimId: String?, initialNumber: String?) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val digits by vm.digits.collectAsState()
    val shown by vm.formatted.collectAsState()
    val suggestions by vm.suggestions.collectAsState()
    val info by vm.info.collectAsState()
    val launcher = rememberCallLauncher(defaultSimId)
    var confirmInvalid by remember { mutableStateOf(false) }

    androidx.compose.runtime.LaunchedEffect(initialNumber) {
        if (!initialNumber.isNullOrEmpty()) vm.set(initialNumber)
    }

    fun tryCall() {
        if (digits.isEmpty()) return
        if (vm.looksInvalid(digits, info)) confirmInvalid = true else launcher.call(digits)
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            items(suggestions, key = { it.contactId }) { c ->
                ListRow(
                    title = c.name,
                    subtitle = c.numbers.firstOrNull()?.number,
                    leading = { UbAvatar(c.name, c.photoUri, 40.dp) },
                    onClick = { c.numbers.firstOrNull()?.let { launcher.call(it.number) } }
                )
            }
        }

        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = shown.ifEmpty { "Enter a number" },
                style = DialNumberStyle,
                color = if (shown.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
                maxLines = 1,
                fontSize = if (shown.length > 16) 24.sp else 34.sp
            )
            val current = info
            if (digits.length >= 3 && current != null) {
                Text(
                    current.title.takeIf { current.displayName != null }
                        ?: current.meta.let { m -> listOfNotNull(m.countryName, m.numberType).joinToString(" · ").ifEmpty { "Unknown Number" } },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                InfoChips(current, Modifier.padding(top = 4.dp))
                if (vm.looksInvalid(digits, current)) {
                    Text(
                        "This does not look like a valid number.",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            KEYS.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    row.forEach { (key, letters) ->
                        Key(key, letters,
                            onClick = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); vm.press(key[0]) },
                            onLongClick = if (key == "0") {
                                { haptic.performHapticFeedback(HapticFeedbackType.LongPress); vm.press('+') }
                            } else null
                        )
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(72.dp), contentAlignment = Alignment.Center) {
                    if (digits.isNotEmpty()) IconButton(onClick = { context.startActivity(ContactsRepository.addIntent(digits)) }) {
                        Icon(Icons.Filled.PersonAdd, "Add to contacts", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Box(
                    Modifier.size(72.dp).clip(CircleShape).background(UbColors.Success)
                        .combinedClickable(onClick = { tryCall() }),
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.Filled.Call, "Call", tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(30.dp)) }
                Box(Modifier.size(72.dp), contentAlignment = Alignment.Center) {
                    if (digits.isNotEmpty()) Box(
                        Modifier.size(56.dp).clip(CircleShape).combinedClickable(onClick = { vm.backspace() }, onLongClick = { vm.clear() }),
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.AutoMirrored.Filled.Backspace, "Delete", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
        }
    }

    if (confirmInvalid) {
        AlertDialog(
            onDismissRequest = { confirmInvalid = false },
            title = { Text("Number may be invalid") },
            text = { Text("$shown does not match the number rules for ${info?.meta?.countryName ?: "this country"}. Call it anyway?") },
            confirmButton = { TextButton(onClick = { confirmInvalid = false; launcher.call(digits) }) { Text("Call anyway") } },
            dismissButton = { TextButton(onClick = { confirmInvalid = false }) { Text("Cancel") } }
        )
    }
    CallLauncherDialogs(launcher)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Key(key: String, letters: String, onClick: () -> Unit, onLongClick: (() -> Unit)?) {
    Box(
        Modifier.size(76.dp).clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(key, fontSize = 28.sp, color = MaterialTheme.colorScheme.onSurface)
            if (letters.isNotEmpty()) Text(letters, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, letterSpacing = 1.sp)
            else Spacer(Modifier.height(11.dp))
        }
    }
}
